package com.castles.seudensdocuments.aplication.core.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class PassportDto {
    private Long id;
    private String passportNumber;
    private LocalDate issueDate;
}
