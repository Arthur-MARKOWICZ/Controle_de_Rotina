package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Ação que precisa da instalação do GitHub (listar repos, ligar repo ao projeto) sem conta conectada. */
public class GithubNaoConectadoException extends ErrorResponseException {

    public GithubNaoConectadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("GitHub não conectado");
        getBody().setDetail("Conecte a sua conta do GitHub em Integrações antes de escolher um repositório.");
    }
}
