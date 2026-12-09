package com.castles.seudensdocuments.aplication.security.exception;

public class UsernameAlreadyExistsException extends RuntimeException{
    public UsernameAlreadyExistsException(String username){
        super("Пользователь с именем " + username + "уже существует");
    }
}
