package com.castles.seudensdocuments.aplication.core.service.task;

import com.castles.seudensdocuments.aplication.core.model.Task;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@RequiredArgsConstructor
public class StubClient {

    private final RestTemplate restTemplate;

    private final ObjectMapper objectMapper;

    public void post(String path, Task task) throws JsonProcessingException{
        //Преобразуем JSON String в JSON
        ObjectNode payload = objectMapper.readValue(task.getPayload(), ObjectNode.class);

        if(payload == null){
            throw new IllegalArgumentException("Отсутствует JSON в задаче");
        }

        //Отправляем HTTP запросы в микросервис заглушку
        var response = restTemplate.postForEntity(path, payload, Void.class);

        if(!response.getStatusCode().is2xxSuccessful()){
            throw new IllegalStateException("Ошибка внешнего сервиса: " + response.getStatusCode());
        }
    }
}
