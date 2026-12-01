package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GoogleCalendarJaConectadoException extends ErrorResponseException {

    public GoogleCalendarJaConectadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Google Calendar já conectado");
        getBody().setDetail("Este usuário já tem o Google Calendar conectado.");
    }
}
