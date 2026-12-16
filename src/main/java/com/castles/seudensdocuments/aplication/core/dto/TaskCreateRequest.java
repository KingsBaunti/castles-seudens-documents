package com.castles.seudensdocuments.aplication.core.dto;

import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.constraints.NotNull;

public record TaskCreateRequest(

        @NotNull(message = "Тип задачи обязателен")
        TaskType type,

        @NotNull(message = "Содержимое задачи обязательно")
        ObjectNode payload

) {
}