package com.castles.stub.controller;

import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

@RestController
@RequiredArgsConstructor
@RequestMapping("/stub")
public class StubController {

    private final BooleanSupplier shouldFail;

    //Отправка письма
    @PostMapping("/email")
    public ResponseEntity<Map<String, String>> email(@RequestBody ObjectNode payload){
        return simulate("email", "Письмо отправлено");
    }

    @PostMapping("/report")
    public ResponseEntity<Map<String, String>> report(@RequestBody ObjectNode payload){
        return simulate("report", "Отчёт сформирован");
    }



    private ResponseEntity<Map<String, String>> simulate(String operation, String result){

        if(shouldFail.getAsBoolean()){
            return ResponseEntity.internalServerError().body(Map.of(
                    "error",
                    "Сбой генерации " + operation
            ));
        }

        return ResponseEntity.ok(Map.of("result", result,
                "id", UUID.randomUUID().toString()));
    }
}
