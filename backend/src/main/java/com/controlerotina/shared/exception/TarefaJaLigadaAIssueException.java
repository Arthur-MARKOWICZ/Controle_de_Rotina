package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** A tarefa já está ligada a uma issue do GitHub (antes do pedido ou porque outro pedido venceu a corrida). */
public class TarefaJaLigadaAIssueException extends ErrorResponseException {

    public TarefaJaLigadaAIssueException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Tarefa já ligada a uma issue");
        getBody().setDetail("Esta tarefa já tem uma issue do GitHub.");
    }
}
