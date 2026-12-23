package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class HabitoJaConcluidoException extends ErrorResponseException {

    public HabitoJaConcluidoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Hábito já concluído");
        getBody().setDetail("O hábito já foi concluído nesta data.");
    }
}
