package com.castles.seudensdocuments.aplication.core.service.task;


import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncTaskProcessor {

    private final TaskTransaction taskTransaction;
    private final TaskHandlerFactory taskHandlerFactory;

    @Async("taskExecutor")
    public CompletableFuture<Void> processTaskAsync(Long id){

        //Захватываем задачу псле освобождения рабочего потока
        taskTransaction.claim(id).ifPresent(this::processOne);

        return CompletableFuture.completedFuture(null);

    }

    private void processOne(Task task){
        Long id = task.getId();
        long version = task.getVersion();

        try{

            TaskHandler handler = taskHandlerFactory.getHandler(task.getTaskType());

            log.info("Задача {}, обработчик {}, поток {}",
                    id,
                    handler.getClass().getSimpleName(),
                    Thread.currentThread().getName());

            handler.handle(task);
        } catch (Exception ex){
            try{
                TaskStatus status = taskTransaction.fail(id, version, errorMessage(ex));

                log.warn("Задача {} получила статус {}, потому что {}",
                        id,
                        status,
                        ex.getClass().getSimpleName());
            } finally{
                //Восстанавливаем признак прерывания потока
                if(ex instanceof InterruptedException){
                    Thread.currentThread().interrupt();
                }
            }

            return;
        }

        taskTransaction.complete(id, version);
        log.info("Задача {} завершена", id);
    }

    private String errorMessage(Exception ex){

        if(ex instanceof RestClientResponseException http){
            return "HTTP " + http.getStatusCode().value();
        }

        String message = ex.getMessage();

        return message == null || message.isBlank()
                ? ex.getClass().getSimpleName()
                : message;

    }
}
