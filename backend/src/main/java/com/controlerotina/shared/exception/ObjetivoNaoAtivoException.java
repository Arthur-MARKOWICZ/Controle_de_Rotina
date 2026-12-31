package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ObjetivoNaoAtivoException extends ErrorResponseException {

    public ObjetivoNaoAtivoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Meta não está ativa");
        getBody().setDetail("Só é possível vincular a uma meta ativa.");
    }
}
