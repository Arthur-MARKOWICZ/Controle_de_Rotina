package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GoogleCalendarNaoEncontradoException extends ErrorResponseException {

    public GoogleCalendarNaoEncontradoException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("Calendário do Google não encontrado");
        getBody().setDetail("O calendário dedicado não existe mais no Google.");
    }
}
