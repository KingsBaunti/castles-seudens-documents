package com.castles.seudensdocuments.aplication.core.service.task;

import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;

public interface TaskHandler {

    TaskType getType();

    void handle(Task task) throws Exception;

}
