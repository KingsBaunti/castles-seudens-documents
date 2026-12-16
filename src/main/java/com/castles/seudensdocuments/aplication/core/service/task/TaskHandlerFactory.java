package com.castles.seudensdocuments.aplication.core.service.task;

import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class TaskHandlerFactory {


    private final Map<TaskType, TaskHandler> handlers = new EnumMap<>(TaskType.class);

    public TaskHandlerFactory(List<TaskHandler> taskHandlers){

        for(TaskHandler handler : taskHandlers){
            TaskType type = handler.getType();

            if(handlers.putIfAbsent(type, handler) != null){
                throw new IllegalStateException("Два обработчика для " + type);
            }
        }

    }

    public boolean supports(TaskType type){
        return handlers.containsKey(type);
    }

    public TaskHandler getHandler(TaskType type){
        TaskHandler handler = handlers.get(type);

        if (handler == null){
            throw new IllegalArgumentException("Нет обработчика для " + type);
        }

        return handler;

    }

}
