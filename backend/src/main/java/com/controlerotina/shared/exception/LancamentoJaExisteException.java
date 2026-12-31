package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class LancamentoJaExisteException extends ErrorResponseException {

    public LancamentoJaExisteException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Lançamento já existe");
        getBody().setDetail("Este identificador já foi usado em outro lançamento.");
    }
}
