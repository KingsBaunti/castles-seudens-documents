package com.castles.seudensdocuments.aplication.security.dto;


import lombok.*;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {
    private int status;
    private Map<String, String> fieldErrors;
}
