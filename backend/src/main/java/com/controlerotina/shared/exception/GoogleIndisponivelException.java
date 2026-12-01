package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GoogleIndisponivelException extends ErrorResponseException {

    public GoogleIndisponivelException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("Google indisponível");
        getBody().setDetail("Não foi possível falar com o Google agora. Tente novamente em instantes.");
    }
}
