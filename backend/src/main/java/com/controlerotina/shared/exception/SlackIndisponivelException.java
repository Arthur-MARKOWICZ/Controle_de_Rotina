package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SlackIndisponivelException extends ErrorResponseException {

    public SlackIndisponivelException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("Slack indisponível");
        getBody().setDetail("Não foi possível falar com o Slack agora. Tente novamente em instantes.");
    }
}
