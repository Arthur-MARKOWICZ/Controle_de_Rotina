package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ContaGithubJaConectadaException extends ErrorResponseException {

    public ContaGithubJaConectadaException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Conta GitHub já conectada");
        getBody().setDetail("Você já tem uma conta do GitHub conectada. Desconecte antes de conectar outra.");
    }
}
