package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ContaGithubNaoConectadaException extends ErrorResponseException {

    public ContaGithubNaoConectadaException() {
        super(HttpStatus.NOT_FOUND);
        getBody().setTitle("Conta GitHub não conectada");
        getBody().setDetail("Você não tem uma conta do GitHub conectada.");
    }
}
