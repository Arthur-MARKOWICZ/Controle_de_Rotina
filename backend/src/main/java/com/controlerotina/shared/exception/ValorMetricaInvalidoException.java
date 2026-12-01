package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ValorMetricaInvalidoException extends ErrorResponseException {

    public ValorMetricaInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Valor inválido");
        getBody().setDetail("Informe um valor inteiro entre 0 e 10000000.");
    }
}
