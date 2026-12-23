package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SlackNaoConectadoException extends ErrorResponseException {

    public SlackNaoConectadoException() {
        super(HttpStatus.NOT_FOUND);
        getBody().setTitle("Slack não conectado");
        getBody().setDetail("Este usuário não tem o Slack conectado.");
    }
}
