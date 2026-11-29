package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class IntegracaoGithubIndisponivelException extends ErrorResponseException {

    public IntegracaoGithubIndisponivelException() {
        super(HttpStatus.SERVICE_UNAVAILABLE);
        getBody().setTitle("Integração com GitHub indisponível");
        getBody().setDetail("A integração com o GitHub não está configurada neste servidor.");
    }
}
