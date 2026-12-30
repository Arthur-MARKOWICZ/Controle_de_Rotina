package com.controlerotina.auth.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.controlerotina.auth.email.EmailProperties;
import com.controlerotina.auth.email.EnviadorEmail;

@Component
public class EmailVerificacaoEmailListener {

    private final EnviadorEmail enviadorEmail;
    private final EmailProperties emailProperties;

    public EmailVerificacaoEmailListener(EnviadorEmail enviadorEmail, EmailProperties emailProperties) {
        this.enviadorEmail = enviadorEmail;
        this.emailProperties = emailProperties;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitar(EmailVerificacaoSolicitadaEvent evento) {
        enviadorEmail.enviarVerificacaoEmail(
                evento.email(), evento.nome(), emailProperties.linkVerificacao(evento.token()));
    }
}
