package com.castles.seudensdocuments.aplication.core.service;

import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import com.castles.seudensdocuments.aplication.core.service.task.AsyncTaskProcessor;
import com.castles.seudensdocuments.aplication.core.service.task.TaskHandler;
import com.castles.seudensdocuments.aplication.core.service.task.TaskHandlerFactory;
import com.castles.seudensdocuments.aplication.core.service.task.TaskTransaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.java.Log;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduledService {

    private final TaskRepository taskRepository;
    private final TaskTransaction taskTransaction;
    private final TaskHandlerFactory taskHandlerFactory;
    private final AsyncTaskProcessor asyncTaskProcessor;

    @Value("${app.tasks.batch-size}")
    private int BATCH_SIZE;

    private final Set<Long> inFlightTaskIds = ConcurrentHashMap.newKeySet();

    @Value("${app.task.processing-timeout-minutes}")
    private long processingTimeoutMinutes;

    @Scheduled(fixedRate = 10_000)
    public void processTasks(){

        log.info("Шедулер запущен. Текущий поток: {}", Thread.currentThread().getName());

        //Восстанавливаем зависшие задачи
        try{
            advancedRetry();
        }catch(RuntimeException e){
            log.error("Ошибка получения задач для восстановления", e);
        }


        //Получаем новые задачи
        List<Long> taskIds;

        try{
            taskIds = taskRepository.findOldestIds(TaskStatus.NEW, PageRequest.of(0,BATCH_SIZE));
            log.info("Найдено задач: {}", taskIds.size());
            log.info("ID задач: {}", taskIds);
        } catch(DataAccessException ex){
            log.error("Не удалось получить ID задач NEW. Пропускаем отправку до следующего запуска", ex);
            return;
        }




        //Передаём задачи в асинхронную обработку
        for(Long id: taskIds){
            if(!inFlightTaskIds.add(id)){
                log.debug("Задача {} уже в очереди или выполняется", id);
                continue;
            }

            try{
                asyncTaskProcessor.processTaskAsync(id).whenComplete((ignored, error) ->
                {
                    inFlightTaskIds.remove(id);

                    if(error != null){
                        logProcessingError(id, error);
                    }
                });

            } catch (TaskRejectedException ex) {
                inFlightTaskIds.remove(id);
                log.warn("Пул не принял задачу {}. Останавливаем отправку текущей партии", id, ex);
                break;

            } catch (RuntimeException ex){
                inFlightTaskIds.remove(id);
                log.error("Не удалось передать задачу {} исполнителю", id, ex);
            }


        }

    }


    private void advancedRetry(){

        //Определяем время для зависших задач
        LocalDateTime deadLine = LocalDateTime.now().minusMinutes(processingTimeoutMinutes);

        //Получаем кандидатов на восстановление
        List<TaskRepository.RetryCandidate> candidates = taskRepository.findRetryCandidates(deadLine);

        log.info("Найдено задач для восстановленияЖ {}", candidates.size());

        //Обрабатываем каждую задачу в отдельной транзакции
        for(TaskRepository.RetryCandidate task: candidates){

            try {
                taskTransaction.advancedRetry(task.getId(), task.getVersion(), deadLine);
            } catch (RuntimeException e) {
                log.error("Ошибка восстановления задачи {}", task.getId(), e);
            }

        }

    }

    private void logProcessingError(Long id, Throwable error){

        Throwable cause = error instanceof CompletionException && error.getCause() != null
                ? error.getCause() : error;

        if(cause instanceof OptimisticLockingFailureException){
            log.warn("Конфликт версий задачи {}", id, cause);
        } else{
            log.error("Ошибка асинхронной обработки задачи {}", id, cause);
        }

    }

}
