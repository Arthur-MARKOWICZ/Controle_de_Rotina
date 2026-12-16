package com.controlerotina.auth.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.controlerotina.auth.email.EmailProperties;
import com.controlerotina.auth.email.EnviadorEmail;

@Component
public class SenhaRedefinicaoEmailListener {

    private final EnviadorEmail enviadorEmail;
    private final EmailProperties emailProperties;

    public SenhaRedefinicaoEmailListener(EnviadorEmail enviadorEmail, EmailProperties emailProperties) {
        this.enviadorEmail = enviadorEmail;
        this.emailProperties = emailProperties;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitar(SenhaRedefinicaoSolicitadaEvent evento) {
        enviadorEmail.enviarRedefinicaoSenha(
                evento.email(), evento.nome(), emailProperties.linkRedefinicao(evento.token()));
    }
}
