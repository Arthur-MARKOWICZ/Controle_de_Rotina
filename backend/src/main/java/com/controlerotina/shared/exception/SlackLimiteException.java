package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SlackLimiteException extends ErrorResponseException {

    public SlackLimiteException() {
        super(HttpStatus.SERVICE_UNAVAILABLE);
        getBody().setTitle("Limite do Slack atingido");
        getBody().setDetail("O Slack limitou as requisições. Tente novamente em instantes.");
    }
}
