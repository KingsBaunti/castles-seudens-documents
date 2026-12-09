package com.castles.seudensdocuments.aplication.security.exception;

public class InvalidRoleException extends RuntimeException{
    public InvalidRoleException(String role){
        super("Роль " + role + " не найдена");
    }
}
