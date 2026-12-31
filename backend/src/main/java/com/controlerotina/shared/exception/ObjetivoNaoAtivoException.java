package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ObjetivoNaoAtivoException extends ErrorResponseException {

    public ObjetivoNaoAtivoException() {
        this("Só é possível vincular a uma meta ativa.");
    }

    public ObjetivoNaoAtivoException(String detalhe) {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Meta não está ativa");
        getBody().setDetail(detalhe);
    }
}
