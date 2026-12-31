package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class AlvoSomadoPorHabitoException extends ErrorResponseException {

    public AlvoSomadoPorHabitoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Alvo somado por hábito");
        getBody().setDetail("O avanço desta meta vem de um hábito. Registre o valor no hábito.");
    }
}
