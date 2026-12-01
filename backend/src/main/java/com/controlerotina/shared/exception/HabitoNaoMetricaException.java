package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class HabitoNaoMetricaException extends ErrorResponseException {

    public HabitoNaoMetricaException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Hábito não é de métrica");
        getBody().setDetail("A operação só vale para hábito do tipo METRICA.");
    }
}
