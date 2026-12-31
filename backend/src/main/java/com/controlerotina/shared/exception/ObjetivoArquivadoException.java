package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ObjetivoArquivadoException extends ErrorResponseException {

    public ObjetivoArquivadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Meta arquivada");
        getBody().setDetail("Reabra a meta antes de concluí-la.");
    }
}
