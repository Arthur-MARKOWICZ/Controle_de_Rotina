package com.controlerotina.integracao.google.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.controlerotina.tarefa.service.TarefaAlteradaEvent;

/** Gatilho rápido (design D9): depois do commit de uma mudança em tarefa, agenda a sincronização. */
@Component
public class GoogleCalendarGatilho {

    private final GoogleCalendarSyncService sync;

    public GoogleCalendarGatilho(GoogleCalendarSyncService sync) {
        this.sync = sync;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoAlterarTarefa(TarefaAlteradaEvent evento) {
        sync.agendar(evento.usuarioId());
    }
}
