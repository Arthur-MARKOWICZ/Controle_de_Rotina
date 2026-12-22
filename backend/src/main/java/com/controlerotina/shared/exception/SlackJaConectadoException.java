package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SlackJaConectadoException extends ErrorResponseException {

    public SlackJaConectadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Slack já conectado");
        getBody().setDetail("Este usuário já tem o Slack conectado.");
    }
}
