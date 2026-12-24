package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionAcessoRevogadoException extends ErrorResponseException {

    public NotionAcessoRevogadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Acesso ao Notion revogado");
        getBody().setDetail("Acesso ao Notion revogado. Cole um token novo.");
    }
}
