package com.controlerotina.integracao.google.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.google.client.GoogleCalendarClient;
import com.controlerotina.integracao.google.client.GoogleOAuthClient;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;
import com.controlerotina.integracao.google.repository.GoogleCalendarConexaoRepository;
import com.controlerotina.usuario.service.ContaExcluindoEvent;

/**
 * Exclusão de conta: lê calendário e token antes da cascata apagar a conexão e, só depois do commit, tenta
 * apagar o calendário e revogar o token no Google. Qualquer falha vai para o log (sem token) e não afeta a
 * exclusão.
 */
@Component
public class DesconexaoNaExclusaoDeConta {

    private static final Logger log = LoggerFactory.getLogger(DesconexaoNaExclusaoDeConta.class);

    private final GoogleCalendarConexaoRepository repository;
    private final GoogleCalendarProperties properties;
    private final TokenCifrador cifrador;
    private final GoogleOAuthClient oauth;
    private final GoogleCalendarClient calendario;

    public DesconexaoNaExclusaoDeConta(
            GoogleCalendarConexaoRepository repository,
            GoogleCalendarProperties properties,
            @Qualifier("googleTokenCifrador") TokenCifrador cifrador,
            GoogleOAuthClient oauth,
            GoogleCalendarClient calendario
    ) {
        this.repository = repository;
        this.properties = properties;
        this.cifrador = cifrador;
        this.oauth = oauth;
        this.calendario = calendario;
    }

    @EventListener
    public void aoExcluirConta(ContaExcluindoEvent evento) {
        if (!properties.disponivel()) {
            return;
        }
        repository.findByUsuarioId(evento.usuarioId())
                .filter(c -> c.getSituacao() == SituacaoConexaoGoogle.ATIVA)
                .ifPresent(conexao -> {
                    String calendarId = conexao.getCalendarId();
                    String refreshCifrado = conexao.getRefreshTokenCifrado();
                    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            limpar(calendarId, refreshCifrado);
                        }
                    });
                });
    }

    void limpar(String calendarId, String refreshCifrado) {
        try {
            String refresh = cifrador.decifrar(refreshCifrado);
            calendario.apagarCalendario(oauth.renovarAccessToken(refresh), calendarId);
            oauth.revogar(refresh);
        } catch (RuntimeException e) {
            log.warn("Conta excluída, mas o Google Calendar não foi limpo: {}", e.getClass().getSimpleName());
        }
    }
}
