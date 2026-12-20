package com.castles.seudensdocuments.aplication.core.service;

import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import com.castles.seudensdocuments.aplication.core.service.task.TaskHandler;
import com.castles.seudensdocuments.aplication.core.service.task.TaskHandlerFactory;
import com.castles.seudensdocuments.aplication.core.service.task.TaskTransaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.java.Log;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduledService {

    private final TaskRepository taskRepository;
    private final TaskTransaction taskTransaction;
    private final TaskHandlerFactory taskHandlerFactory;

    @Value("${app.task.processing-timeout-minutes}")
    private long processingTimeoutMinutes;

    @Scheduled(fixedRate = 10000)
    public void processTasks(){
        log.info("Шедулер запущен. Текущий поток: {}", Thread.currentThread().getName());

        //Восстанавливаем зависшие задачи
        try{
            advancedRetry();
        }catch(RuntimeException e){
            log.error("Ошибка получения задач для восстановления", e);
        }


        //Получаем новые задачи
        List<Long> taskIds = taskRepository.findOldestIds(TaskStatus.NEW, PageRequest.of(0,10));

        log.info("Найдено задач: {}", taskIds.size());
        log.info("ID задач: {}", taskIds);

        for(Long id: taskIds){
            try{
                //Пытаемся захватить задачу
                taskTransaction.claim(id).ifPresent(this::processOne);

            } catch (OptimisticLockingFailureException ex) {

                log.warn("Конфликт версий задачи {}", id, ex);

            } catch (RuntimeException exception){
                log.error("Ошибка при захвате задачи {}", id, exception);
            }


        }

    }

    private void processOne(Task task){

        Long id = task.getId();
        long version = task.getVersion();

        try{

            //Выбираем обработчик задачи
            TaskHandler handler = taskHandlerFactory.getHandler(task.getTaskType());

            log.info("Задача {} передана обьработчику {}", task.getId(), handler.getClass().getSimpleName());

            // Выполняем задачу
            handler.handle(task);

        } catch(Exception exception){

            // Получаем описание ошибки
            String message = exception instanceof RestClientResponseException http
                    ? "HTTP " + http.getStatusCode().value()
                    : exception.getMessage();

            if (message == null || message.isBlank()) {
                message = exception.getClass().getSimpleName();
            }

            // Сохраняем неудачный результат
            TaskStatus status = taskTransaction.fail(id, version, message);

            log.warn("Задача {} получила статус {}, причина {}", id, status, exception.getClass().getSimpleName());

            return;
        }

        // Сохраняем успешный результат
        taskTransaction.complete(id, version);

        log.info("Задача {} завершена", id);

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

}
