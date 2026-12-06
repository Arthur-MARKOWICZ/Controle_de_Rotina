package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class AntecedenciaLembreteInvalidaException extends ErrorResponseException {

    public AntecedenciaLembreteInvalidaException(Integer valor) {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Antecedência de lembrete inválida");
        getBody().setDetail("Use 0, 5 ou 10 minutos antes do horário.");
        getBody().setProperty("valor", valor);
    }
}
