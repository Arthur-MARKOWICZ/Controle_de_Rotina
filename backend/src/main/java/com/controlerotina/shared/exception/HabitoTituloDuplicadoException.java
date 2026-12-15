package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class HabitoTituloDuplicadoException extends ErrorResponseException {

    public HabitoTituloDuplicadoException(String titulo) {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Hábito já existe");
        getBody().setDetail("Já existe um hábito com este título.");
        getBody().setProperty("titulo", titulo);
    }
}
