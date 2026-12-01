package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GithubSugestaoNaoEncontradaException extends ErrorResponseException {

    public GithubSugestaoNaoEncontradaException() {
        super(HttpStatus.NOT_FOUND);
        getBody().setTitle("Sugestão GitHub não encontrada");
        getBody().setDetail("Sugestão inexistente ou sem permissão de acesso.");
    }
}
