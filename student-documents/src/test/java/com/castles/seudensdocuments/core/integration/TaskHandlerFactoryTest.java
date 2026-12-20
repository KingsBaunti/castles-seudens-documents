package com.castles.seudensdocuments.core.integration;

import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import com.castles.seudensdocuments.aplication.core.service.task.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TaskHandlerFactoryTest {

    private StubClient stubClient;
    private TaskHandlerFactory factory;

    @BeforeEach
    void setUp() {

        stubClient = mock(StubClient.class);

        factory = new TaskHandlerFactory(
                List.of(
                        new EmailTaskHandler(stubClient),
                        new ReportTaskHandler(stubClient)
                )
        );
    }

    @Test
    void shouldHandleEmailTask() throws Exception {

        Task task = new Task(TaskType.EMAIL, "{}");

        TaskHandler handler =
                factory.getHandler(task.getTaskType());

        handler.handle(task);

        verify(stubClient).post("/stub/email", task);
    }

    @Test
    void shouldHandleReportTask() throws Exception {

        Task task = new Task(TaskType.REPORT, "{}");

        TaskHandler handler =
                factory.getHandler(task.getTaskType());

        handler.handle(task);

        verify(stubClient).post("/stub/report", task);
    }

    @Test
    void shouldRejectUnsupportedTaskType() {

        assertThrows(
                IllegalArgumentException.class,
                () -> factory.getHandler(TaskType.STUDENT_EXPORT_PDF)
        );
    }

    @Test
    void shouldRejectDuplicateHandlers() {

        assertThrows(
                IllegalStateException.class,
                () -> new TaskHandlerFactory(
                        List.of(
                                new EmailTaskHandler(stubClient),
                                new EmailTaskHandler(stubClient)
                        )
                )
        );
    }
}