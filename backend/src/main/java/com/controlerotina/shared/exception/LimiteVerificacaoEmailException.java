package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class LimiteVerificacaoEmailException extends ErrorResponseException {

    public LimiteVerificacaoEmailException() {
        super(HttpStatus.TOO_MANY_REQUESTS);
        getBody().setTitle("Muitas tentativas");
        getBody().setDetail("Aguarde antes de pedir outro e-mail de confirmação.");
    }
}
