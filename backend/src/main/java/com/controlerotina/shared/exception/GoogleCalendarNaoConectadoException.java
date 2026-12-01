package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GoogleCalendarNaoConectadoException extends ErrorResponseException {

    public GoogleCalendarNaoConectadoException() {
        super(HttpStatus.NOT_FOUND);
        getBody().setTitle("Conexão com Google Calendar não encontrada");
        getBody().setDetail("Este usuário não tem o Google Calendar conectado.");
    }
}
