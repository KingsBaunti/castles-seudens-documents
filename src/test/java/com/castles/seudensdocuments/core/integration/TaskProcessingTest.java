package com.castles.seudensdocuments.core.integration;

import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import org.junit.jupiter.api.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public class TaskProcessingTest {

    @Test
    void shouldCompleteTask() {

        Task task = new Task(TaskType.EMAIL, "{}");

        task.startProcessing();

        task.complete();

        assertEquals(TaskStatus.COMPLETED, task.getStatus());
        assertEquals(0, task.getRetryAttempts());
        assertNull(task.getErrorMessage());
        assertEquals(task.getProcessedAt(), task.getProcessingStartedAt());
        assertNotNull(task.getProcessedAt());
    }

    @Test
    void shouldNotCompleteNewTask() {

        Task task = new Task(TaskType.EMAIL, "{}");

        assertThrows(
                IllegalStateException.class,
                task::complete
        );
    }
}
