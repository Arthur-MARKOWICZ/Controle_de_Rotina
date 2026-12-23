package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class JanelaOcupacaoInvalidaException extends ErrorResponseException {

    public JanelaOcupacaoInvalidaException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Janela inválida");
        getBody().setDetail("O fim precisa ser depois do início.");
    }
}
