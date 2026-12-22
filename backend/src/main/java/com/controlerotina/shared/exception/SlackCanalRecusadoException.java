package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** O Slack recusou o canal: {@code not_in_channel}, {@code channel_not_found} ou {@code is_archived}. */
public class SlackCanalRecusadoException extends ErrorResponseException {

    private final String erro;

    public SlackCanalRecusadoException(String erro) {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
        this.erro = erro;
        switch (erro) {
            case "not_in_channel" -> {
                getBody().setTitle("O bot não está no canal");
                getBody().setDetail("O bot não está no canal. Digite /invite @Rotina no canal e salve de novo.");
            }
            case "is_archived" -> {
                getBody().setTitle("Canal arquivado");
                getBody().setDetail("O canal está arquivado. Escolha outro canal.");
            }
            default -> {
                getBody().setTitle("Canal não encontrado");
                getBody().setDetail("O canal não foi encontrado. Confira o nome ou o ID; em canal privado, convide o bot.");
            }
        }
    }

    public String getErro() {
        return erro;
    }
}
