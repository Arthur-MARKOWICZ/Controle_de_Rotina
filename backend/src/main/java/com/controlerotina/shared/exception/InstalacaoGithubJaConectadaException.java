package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class InstalacaoGithubJaConectadaException extends ErrorResponseException {

    public InstalacaoGithubJaConectadaException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Instalação já conectada");
        getBody().setDetail("Esta instalação do GitHub já está ligada a outro usuário.");
    }
}
