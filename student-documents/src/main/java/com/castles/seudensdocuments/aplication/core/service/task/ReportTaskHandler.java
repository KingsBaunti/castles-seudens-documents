package com.castles.seudensdocuments.aplication.core.service.task;


import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReportTaskHandler implements TaskHandler{

    private final StubClient stubClient;

    @Override
    public TaskType getType(){
        return TaskType.REPORT;
    }

    @Override
    public void handle(Task task) throws Exception{
        stubClient.post("/stub/report", task);
    }


}
