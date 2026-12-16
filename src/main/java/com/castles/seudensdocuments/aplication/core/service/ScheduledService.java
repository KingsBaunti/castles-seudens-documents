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
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduledService {

    private final TaskRepository taskRepository;
    private final TaskTransaction taskTransaction;
    private final TaskHandlerFactory taskHandlerFactory;

    @Scheduled(fixedRate = 10000)
    public void processTasks(){
        log.info("Шедулер запущен. Текущий поток: {}", Thread.currentThread().getName());

        List<Long> taskIds = taskRepository.findOldestIds(TaskStatus.NEW, PageRequest.of(0,10));

        log.info("Найдено задач: {}", taskIds.size());
        log.info("ID задач: {}", taskIds);

        for(Long id: taskIds){
            try{
                //Пытаемся захватить задачу
                Optional<Task> claimedTask = taskTransaction.claim(id);

                claimedTask.ifPresent(this::processOne);

            } catch (RuntimeException exception){
                log.error("Ошибка при захвате задачи {}", id, exception);
            }


        }

    }

    private void processOne(Task task){

        try{

            TaskHandler handler = taskHandlerFactory.getHandler(task.getTaskType());

            log.info("Задача {} передана обьработчику {}", task.getId(), handler.getClass().getSimpleName());

        } catch(Exception exception){
            log.error("Ошбика обработки залдачи {}", task.getId(), exception);
        }

    }

}
