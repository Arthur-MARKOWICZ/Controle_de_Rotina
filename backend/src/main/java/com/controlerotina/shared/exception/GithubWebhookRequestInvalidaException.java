package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GithubWebhookRequestInvalidaException extends ErrorResponseException {

    public GithubWebhookRequestInvalidaException(String detalhe) {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Webhook inválido");
        getBody().setDetail(detalhe);
    }
}
