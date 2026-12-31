package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class MetaSemAlvoException extends ErrorResponseException {

    public MetaSemAlvoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Meta sem alvo");
        getBody().setDetail("Defina um alvo na meta para lançar avanços.");
    }
}
