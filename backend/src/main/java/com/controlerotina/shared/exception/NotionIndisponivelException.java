package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionIndisponivelException extends ErrorResponseException {

    public NotionIndisponivelException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("Notion indisponível");
        getBody().setDetail("Não foi possível falar com o Notion agora. Tente novamente em instantes.");
    }
}
