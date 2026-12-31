package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class AlvoInvalidoException extends ErrorResponseException {

    public AlvoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Alvo inválido");
        getBody().setDetail("Informe um valor inteiro de 1 a 10000000 e uma unidade de até 30 caracteres.");
    }
}
