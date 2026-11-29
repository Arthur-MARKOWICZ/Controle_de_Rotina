package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GithubIndisponivelException extends ErrorResponseException {

    public GithubIndisponivelException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("GitHub indisponível");
        getBody().setDetail("Não foi possível falar com o GitHub agora. Tente novamente em instantes.");
    }
}
