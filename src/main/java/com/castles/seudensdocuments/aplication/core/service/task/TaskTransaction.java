package com.castles.seudensdocuments.aplication.core.service.task;

import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TaskTransaction {

    private final TaskRepository taskRepository;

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
}
