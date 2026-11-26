package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class StateIntegracaoInvalidoException extends ErrorResponseException {

    public StateIntegracaoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("State inválido");
        getBody().setDetail("O link de conexão é inválido ou expirou. Tente conectar de novo.");
    }
}
