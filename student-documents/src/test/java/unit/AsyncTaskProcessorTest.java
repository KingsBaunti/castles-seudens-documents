package unit;

import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import com.castles.seudensdocuments.aplication.core.service.task.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpServerErrorException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus.FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("taskAsync")
public class AsyncTaskProcessorTest {

    private static final Long ID = 51L;
    private static final long VERSION = 7L;

    private TaskTransaction transaction;
    private StubClient client;
    private AsyncTaskProcessor processor;

    @BeforeEach
    void setUp() {

        transaction = mock(TaskTransaction.class);

        client = mock(StubClient.class);

        // Фабрика и обработчики настоящие. Заменяем только работу с БД и HTTP.
        TaskHandlerFactory factory = new TaskHandlerFactory(
                List.of(
                        new EmailTaskHandler(client),
                        new ReportTaskHandler(client)));

        processor = new AsyncTaskProcessor(transaction, factory);
    }

    @Test
    @DisplayName("После захвата EMAIL вызывается нужный обработчик, затем complete")
    void shouldCompleteAfterSendingEmail() throws Exception {

        Task task = givenClaimedTask(TaskType.EMAIL);

        CompletableFuture<Void> result = processor.processTaskAsync(ID);

        assertNull(result.resultNow());

        // Проверяем последовательность вызовов.
        InOrder order = inOrder(transaction, client);

        order.verify(transaction).claim(ID);

        order.verify(client).post("/stub/email", task);

        order.verify(transaction).complete(ID, VERSION);

        verifyNoMoreInteractions(transaction, client);
    }

    @Test
    @DisplayName("Если claim вернул пустой результат, HTTP и запись результата пропускаются")
    void shouldSkipWhenClaimFails() {

        when(transaction.claim(ID)).thenReturn(Optional.empty());

        processor.processTaskAsync(ID);

        verify(transaction).claim(ID);

        verifyNoMoreInteractions(transaction);

        verifyNoInteractions(client);
    }

    @Test
    @DisplayName("Ответ HTTP 500 при создании отчёта приводит к fail вместо complete")
    void shouldRecordHttpFailure() throws Exception {

        Task task = givenClaimedTask(TaskType.REPORT);

        // Имитируем ошибку внешнего сервиса.
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR))
                .when(client).post("/stub/report", task);

        when(transaction.fail(ID, VERSION, "HTTP 500")).thenReturn(FAILED);

        CompletableFuture<Void> result = processor.processTaskAsync(ID);

        assertNull(result.resultNow());

        verify(transaction).claim(ID);

        verify(client).post("/stub/report", task);

        verify(transaction).fail(ID, VERSION, "HTTP 500");

        verifyNoMoreInteractions(transaction, client);
    }

    @Test
    @DisplayName("Конфликт версий при complete не запускает повторную отправку или fail")
    void shouldPropagateCompletionConflict() throws Exception {

        Task task = givenClaimedTask(TaskType.EMAIL);

        var conflict = new OptimisticLockingFailureException("Попытка устарела");

        doThrow(conflict).when(transaction).complete(ID, VERSION);

        var thrown = assertThrows(OptimisticLockingFailureException.class,
                () -> processor.processTaskAsync(ID));

        assertSame(conflict, thrown);

        verify(transaction).claim(ID);

        verify(client).post("/stub/email", task);

        verify(transaction).complete(ID, VERSION);

        verifyNoMoreInteractions(transaction, client);
    }

    // Подготавливаем уже захваченную задачу.
    private Task givenClaimedTask(TaskType type) {

        Task task = new Task(type, "{}");

        task.startProcessing();

        ReflectionTestUtils.setField(task, "id", ID);

        ReflectionTestUtils.setField(task, "version", VERSION);

        when(transaction.claim(ID))
                .thenReturn(Optional.of(task));

        return task;
    }

}
