package com.castles.seudensdocuments.aplication.core.service.task;

import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TaskTransaction {

    private final TaskRepository taskRepository;

    @Value("${app.task.max-attempts}")
    private int MAX_ATTEMPPTS;

    //Захватываем задачу в отдельной транзкции
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Task> claim(Long id){

        //Получаем Task NEW из БД
        Optional<Task> task = taskRepository.findByIdAndStatus(id, TaskStatus.NEW);

        //И переводим её в PROCESSING
        task.ifPresent(Task::startProcessing);

        //При завершении транзакции Hibernate сохранит изменения
        return task;
    }

    //Успешное завершение задачи
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(Long id, long version){

        Task task = currentAttempt(id, version);

        task.complete();
    }

    // Неудачное завершение задачи
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public TaskStatus fail(Long id, long version, String message) {

        Task task = currentAttempt(id, version);

        task.fail(message, MAX_ATTEMPPTS);

        return task.getStatus();
    }

    // Получаем задачу и проверяем актуальность попытки для защиты от дублирующей обработки со стороны БД
    private Task currentAttempt(Long id, long version) {

        return taskRepository
                .findByIdAndStatus(id, TaskStatus.PROCESSING)
                .filter(task -> task.getVersion() == version)
                .orElseThrow(() ->
                        new OptimisticLockingFailureException(
                                "Попытка устарела. Задача "
                                        + id + ", версия " + version
                        )
                );
    }

    //Повторная отправка таска в цикл обработки
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void advancedRetry(Long id, long version, LocalDateTime deadLine){

        Optional<Task> task = taskRepository.lockRetryCandidate(id, version);

        task.ifPresent(t -> t.advanceRetry(deadLine, MAX_ATTEMPPTS));

    }


}
