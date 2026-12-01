package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GithubSugestaoJaProcessadaException extends ErrorResponseException {

    public GithubSugestaoJaProcessadaException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Sugestão GitHub já processada");
        getBody().setDetail("A sugestão já foi aceita ou descartada e não pode ser alterada.");
    }
}
