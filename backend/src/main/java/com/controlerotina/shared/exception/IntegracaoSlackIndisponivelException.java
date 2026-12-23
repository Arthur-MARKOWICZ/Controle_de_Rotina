package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class IntegracaoSlackIndisponivelException extends ErrorResponseException {

    public IntegracaoSlackIndisponivelException() {
        super(HttpStatus.SERVICE_UNAVAILABLE);
        getBody().setTitle("Integração com Slack indisponível");
        getBody().setDetail("A integração com o Slack não está configurada neste servidor.");
    }
}
