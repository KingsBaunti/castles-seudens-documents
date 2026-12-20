package com.castles.seudensdocuments.aplication.core.service;

import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.dto.TaskCreateRequest;
import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import com.castles.seudensdocuments.aplication.core.service.task.TaskHandlerFactory;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TaskService {

    private final TaskRepository taskRepository;

    private final TaskHandlerFactory taskHandlerFactory;

    @Transactional
    public ResponseEntity<Task> createTask(TaskCreateRequest request){

        if(!taskHandlerFactory.supports(request.type())){
            return ResponseEntity.badRequest().build();
        }

        Task task = new Task(
                request.type(),
                request.payload().toString()
        );

        Task savedTask = taskRepository.save(task);

        return ResponseEntity.accepted().body(savedTask);
    }

}
