package unit.model;

import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@Tag("taskAsync")
public class TaskProcessingTest {

    private static final int MAX_ATTEMPTS = 3;

    @Test
    @DisplayName("При завершении сохраняется время начала и заполняется время окончания")
    void shouldCompleteTask() {

        Task task = new Task(TaskType.EMAIL, "{}");

        assertEquals(TaskStatus.NEW, task.getStatus());

        task.startProcessing();

        assertEquals(TaskStatus.PROCESSING, task.getStatus());

        LocalDateTime started = task.getProcessingStartedAt();

        assertNotNull(started);
        assertNull(task.getProcessedAt());

        task.complete();

        assertEquals(TaskStatus.COMPLETED, task.getStatus());
        assertEquals(0, task.getRetryAttempts());
        assertNull(task.getErrorMessage());
        assertEquals(started, task.getProcessingStartedAt());
        assertNotNull(task.getProcessedAt());

    }

    @Test
    @DisplayName("Нельзя завершить задачу до захвата")
    void shouldNotCompleteNewTask() {

        Task task = new Task(TaskType.EMAIL, "{}");

        assertThrows(
                IllegalStateException.class,
                task::complete
        );

        assertEquals(TaskStatus.NEW, task.getStatus());
        assertNull(task.getProcessedAt());
    }

    @Test
    @DisplayName("После успешного повтора ошибка очищается, счётчик сохраняется")
    void shouldRecoverAfterFailure(){
        Task task = new Task(TaskType.REPORT, "{}");

        task.startProcessing();

        task.fail("HTTP 500", MAX_ATTEMPTS);

        assertEquals(TaskStatus.FAILED, task.getStatus());
        assertEquals(1, task.getRetryAttempts());
        assertEquals("HTTP 500", task.getErrorMessage());

        // Первый проход восстановления.
        task.advanceRetry(LocalDateTime.MIN, MAX_ATTEMPTS);

        assertEquals(TaskStatus.IN_RETRY, task.getStatus());

        // Второй проход восстановления.
        task.advanceRetry(LocalDateTime.MIN, MAX_ATTEMPTS);

        assertEquals(TaskStatus.NEW, task.getStatus());

        task.startProcessing();

        assertNull(task.getProcessedAt());

        task.complete();

        assertEquals(TaskStatus.COMPLETED, task.getStatus());
        assertNull(task.getErrorMessage());
        assertEquals(1, task.getRetryAttempts());
    }

    @Test
    @DisplayName("После третьей ошибки задача больше не возвращается в NEW")
    void shouldStopAfterThirdFailure() {

        Task task = new Task(TaskType.EMAIL, "{}");

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {

            task.startProcessing();

            task.fail("HTTP 500", MAX_ATTEMPTS);

            assertEquals(attempt, task.getRetryAttempts());

            if (attempt < MAX_ATTEMPTS) {

                assertEquals(TaskStatus.FAILED, task.getStatus());

                task.advanceRetry(LocalDateTime.MIN, MAX_ATTEMPTS);
                task.advanceRetry(LocalDateTime.MIN, MAX_ATTEMPTS);

                assertEquals(TaskStatus.NEW, task.getStatus());
            }
        }

        assertEquals(TaskStatus.PERMANENTLY_FAILED, task.getStatus());

        task.advanceRetry(LocalDateTime.MIN, MAX_ATTEMPTS);

        assertEquals(TaskStatus.PERMANENTLY_FAILED, task.getStatus());
    }
}
