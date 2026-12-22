package com.castles.seudensdocuments.aplication.security.exception;

import com.castles.seudensdocuments.aplication.security.dto.ErrorResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex){

        Map<String, String> errors = new LinkedHashMap<>();

        ex.getBindingResult().getFieldErrors()
                .forEach(error -> {
                    String message = error.getDefaultMessage() == null
                            ? "Некорректное значение " : error.getDefaultMessage();
                    errors.merge(error.getField(), message,
                            (oldText, newText) -> oldText + "; " + newText);
                        });
        return badRequest(errors);
    }

    @ExceptionHandler(UsernameAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleUsernameExists(UsernameAlreadyExistsException ex){
        return badRequest(Map.of("username", ex.getMessage()));
    }

    @ExceptionHandler(InvalidRoleException.class)
    public ResponseEntity<ErrorResponse> nandleInvalidRole(InvalidRoleException ex){
        return badRequest(Map.of("role", ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleInvalidJson(HttpMessageNotReadableException ex){
        return badRequest(Map.of("request", "Некорректный JSON или тип данных"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDatabaseConstraint(DataIntegrityViolationException ex){
        return badRequest(Map.of("request", "Нарушено ограничение целостности данных"));
    }


    private ResponseEntity<ErrorResponse> badRequest(Map<String, String> fieldErrors){
        return ResponseEntity.badRequest().body(
                ErrorResponse.builder()
                        .status(400)
                        .fieldErrors(fieldErrors)
                        .build()
        );
    }
}
