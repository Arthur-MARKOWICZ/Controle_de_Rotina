package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class UnidadeHabitoInvalidaException extends ErrorResponseException {

    public UnidadeHabitoInvalidaException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Unidade inválida");
        getBody().setDetail("Informe uma unidade com 1 a 30 caracteres.");
    }
}
