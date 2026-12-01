package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class HabitoMetricaSemTimerException extends ErrorResponseException {

    public HabitoMetricaSemTimerException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Hábito de métrica não usa timer");
        getBody().setDetail("Hábito por quantidade não tem timer nem conclusão direta; lance o valor do dia.");
    }
}
