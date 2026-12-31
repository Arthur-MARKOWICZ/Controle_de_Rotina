package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ObjetivoNaoEncontradoException extends ErrorResponseException {

    public ObjetivoNaoEncontradoException() {
        super(HttpStatus.NOT_FOUND);
        getBody().setTitle("Meta não encontrada");
        getBody().setDetail("Meta inexistente ou sem permissão de acesso.");
    }
}
