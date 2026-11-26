package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class InstalacaoGithubNaoEncontradaException extends ErrorResponseException {

    public InstalacaoGithubNaoEncontradaException(long installationId) {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Instalação do GitHub não encontrada");
        getBody().setDetail("O GitHub não reconhece esta instalação do App.");
        getBody().setProperty("installationId", installationId);
    }
}
