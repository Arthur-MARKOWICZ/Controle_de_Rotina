package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SlackCanalInvalidoException extends ErrorResponseException {

    public SlackCanalInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Canal inválido");
        getBody().setDetail("Informe o nome ou o ID de um canal.");
    }
}
