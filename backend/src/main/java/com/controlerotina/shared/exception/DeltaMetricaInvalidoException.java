package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class DeltaMetricaInvalidoException extends ErrorResponseException {

    public DeltaMetricaInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Delta inválido");
        getBody().setDetail("Informe um delta inteiro diferente de 0, com módulo de até 100000.");
    }
}
