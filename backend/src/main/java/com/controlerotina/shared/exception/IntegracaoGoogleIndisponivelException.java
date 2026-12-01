package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class IntegracaoGoogleIndisponivelException extends ErrorResponseException {

    public IntegracaoGoogleIndisponivelException() {
        super(HttpStatus.SERVICE_UNAVAILABLE);
        getBody().setTitle("Integração com Google Calendar indisponível");
        getBody().setDetail("A integração com o Google Calendar não está configurada neste servidor.");
    }
}
