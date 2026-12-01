package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GithubWebhookAssinaturaInvalidaException extends ErrorResponseException {

    public GithubWebhookAssinaturaInvalidaException() {
        super(HttpStatus.UNAUTHORIZED);
        getBody().setTitle("Assinatura inválida");
        getBody().setDetail("A assinatura do webhook do GitHub é inválida ou está ausente.");
    }
}
