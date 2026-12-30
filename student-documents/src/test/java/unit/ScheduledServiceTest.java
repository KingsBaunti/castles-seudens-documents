package unit;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.service.ScheduledService;
import com.castles.seudensdocuments.aplication.core.service.task.AsyncTaskProcessor;
import com.castles.seudensdocuments.aplication.core.service.task.TaskTransaction;
import com.castles.seudensdocuments.aplication.core.service.task.TaskHandlerFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus.NEW;
import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.mockito.Mockito.*;


@Tag("taskAsync")
@Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
public class ScheduledServiceTest {

    private static final PageRequest FIRST_BATCH = PageRequest.of(0, 10);

    private TaskRepository repository;
    private TaskTransaction transaction;
    private AsyncTaskProcessor processor;
    private ScheduledService scheduler;
    private TaskHandlerFactory handlerFactory;

    @BeforeEach
    void setUp() {

        repository = mock(TaskRepository.class);
        transaction = mock(TaskTransaction.class);
        handlerFactory = mock(TaskHandlerFactory.class);
        processor = mock(AsyncTaskProcessor.class);

        scheduler = new ScheduledService(
                repository,
                transaction,
                handlerFactory,
                processor
        );

        ReflectionTestUtils.setField(scheduler, "processingTimeoutMinutes", 1L);
        ReflectionTestUtils.setField(scheduler, "BATCH_SIZE", 10);

        // Задачи для восстановления отсутствуют.
        when(repository.findRetryCandidates(any(LocalDateTime.class))).thenReturn(List.of());
    }

    @Test
    @DisplayName("Пока ID 51 занят, он пропускается, а следующая задача отправляется")
    void shouldSkipBusyIdUntilCompletion() {

        CompletableFuture<Void> pending = new CompletableFuture<>();

        when(repository.findOldestIds(NEW, FIRST_BATCH))
                .thenReturn(List.of(51L))
                .thenReturn(List.of(51L, 52L))
                .thenReturn(List.of(51L));

        when(processor.processTaskAsync(51L))
                .thenReturn(pending)
                .thenReturn(completedFuture(null));

        when(processor.processTaskAsync(52L))
                .thenReturn(completedFuture(null));

        // Первый запуск планировщика.
        scheduler.processTasks();

        verify(processor).processTaskAsync(51L);

        // Второй запуск. Задача 51 ещё выполняется.
        scheduler.processTasks();

        verify(processor, times(1)).processTaskAsync(51L);

        verify(processor).processTaskAsync(52L);

        // Вручную завершаем выполнение задачи 51.
        pending.complete(null);

        // Третий запуск планировщика.
        scheduler.processTasks();

        verify(processor, times(2)).processTaskAsync(51L);

        verifyNoMoreInteractions(processor);
    }

    @Test
    @DisplayName("После исключительного завершения освобождается ID для новой попытки")
    void shouldReleaseIdAfterExceptionalCompletion() {

        CompletableFuture<Void> pending = new CompletableFuture<>();

        when(repository.findOldestIds(NEW, FIRST_BATCH)).thenReturn(List.of(51L));

        when(processor.processTaskAsync(51L))
                .thenReturn(pending)
                .thenReturn(completedFuture(null));

        scheduler.processTasks();

        verify(processor).processTaskAsync(51L);

        // Имитируем ошибку асинхронного выполнения.
        pending.completeExceptionally( new IllegalStateException("Ошибка захвата"));

        scheduler.processTasks();

        verify(processor, times(2)).processTaskAsync(51L);

    }

    @Test
    @DisplayName("При отказе пула отправка партии прекращается, следующий цикл принимает оба ID")
    void shouldStopBatchAndRetryRejectedIdOnNextRun() {

        when(repository.findOldestIds(NEW, FIRST_BATCH)).thenReturn(List.of(51L, 52L));

        when(processor.processTaskAsync(51L))
                .thenThrow(new TaskRejectedException("Очередь заполнена"))
                .thenReturn(completedFuture(null));

        when(processor.processTaskAsync(52L)).thenReturn(completedFuture(null));

        // Первый запуск. Очередь переполнена.
        scheduler.processTasks();

        verify(processor).processTaskAsync(51L);

        verify(processor, never()).processTaskAsync(52L);

        // Отказ пула не должен расходовать попытку обработки.
        verifyNoInteractions(transaction);

        // Второй запуск. Пул снова принимает задачи.
        scheduler.processTasks();

        verify(processor, times(2)).processTaskAsync(51L);

        verify(processor).processTaskAsync(52L);

        verifyNoMoreInteractions(processor);
    }

    @Test
    @DisplayName("Ошибка отправки одной задачи не блокирует остальные ID и повтор")
    void shouldContinueAfterSubmissionError() {

        when(repository.findOldestIds(NEW, FIRST_BATCH))
                .thenReturn(List.of(51L, 52L))
                .thenReturn(List.of(51L));

        when(processor.processTaskAsync(51L)).
                thenThrow( new IllegalStateException("Ошибка отправки"))
                .thenReturn(completedFuture(null));

        when(processor.processTaskAsync(52L)).thenReturn(completedFuture(null));

        scheduler.processTasks();

        verify(processor).processTaskAsync(51L);

        verify(processor).processTaskAsync(52L);

        scheduler.processTasks();

        verify(processor, times(2)).processTaskAsync(51L);

        verifyNoMoreInteractions(processor);
    }

    @Test
    @DisplayName("После сбоя чтения NEW следующий запуск снова обращается к репозиторию")
    void shouldRecoverAfterReadError() {

        when(repository.findOldestIds(NEW, FIRST_BATCH))
                .thenThrow(new DataAccessResourceFailureException("БД недоступна"))
                .thenReturn(List.of(51L));

        when(processor.processTaskAsync(51L)).thenReturn(completedFuture(null));

        // Первый запуск. БД недоступна.
        scheduler.processTasks();

        verifyNoInteractions(processor);

        // Второй запуск. БД снова доступна.
        scheduler.processTasks();

        verify(repository, times(2)).findOldestIds(NEW, FIRST_BATCH);

        verify(processor).processTaskAsync(51L);
    }

}
