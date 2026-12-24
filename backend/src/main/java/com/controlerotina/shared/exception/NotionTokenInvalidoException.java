package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionTokenInvalidoException extends ErrorResponseException {

    public NotionTokenInvalidoException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
        getBody().setTitle("Token do Notion inválido");
        getBody().setDetail("O Notion recusou o token. Copie o segredo da integração interna e tente de novo.");
    }
}
