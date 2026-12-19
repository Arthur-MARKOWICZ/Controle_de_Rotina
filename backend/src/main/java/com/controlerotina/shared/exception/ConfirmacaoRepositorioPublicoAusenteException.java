package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Ligar issues automáticas num repo público (ou de visibilidade desconhecida) exige confirmação no pedido. */
public class ConfirmacaoRepositorioPublicoAusenteException extends ErrorResponseException {

    public ConfirmacaoRepositorioPublicoAusenteException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
        getBody().setTitle("Confirmação de repositório público ausente");
        getBody().setDetail("Para ligar a criação automática de issues num repositório público, confirme que o título e a descrição de toda tarefa nova ficarão visíveis.");
    }
}
