package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class IntegracaoNotionIndisponivelException extends ErrorResponseException {

    public IntegracaoNotionIndisponivelException() {
        super(HttpStatus.SERVICE_UNAVAILABLE);
        getBody().setTitle("Integração com Notion indisponível");
        getBody().setDetail("A integração com o Notion não está configurada neste servidor.");
    }
}
