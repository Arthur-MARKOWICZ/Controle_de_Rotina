package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class FeedNaoEncontradoException extends ErrorResponseException {

    public FeedNaoEncontradoException() {
        super(HttpStatus.NOT_FOUND);
        getBody().setTitle("Feed não encontrado");
        getBody().setDetail("Não há feed de calendário ativo para este pedido.");
    }
}
