package com.controlerotina.integracao.github.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.controlerotina.integracao.github.client.GithubAppClient;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.usuario.service.ContaExcluindoEvent;

/**
 * Exclusão de conta: lê a instalação antes da cascata apagar a linha e, só depois do commit, tenta
 * desinstalar o App no GitHub. Qualquer falha vai para o log e não afeta a exclusão.
 */
@Component
public class DesinstalacaoNaExclusaoDeConta {

    private static final Logger log = LoggerFactory.getLogger(DesinstalacaoNaExclusaoDeConta.class);

    private final GithubInstalacaoRepository repository;
    private final GithubAppClient client;

    public DesinstalacaoNaExclusaoDeConta(GithubInstalacaoRepository repository, GithubAppClient client) {
        this.repository = repository;
        this.client = client;
    }

    @EventListener
    public void aoExcluirConta(ContaExcluindoEvent evento) {
        if (!client.disponivel()) {
            return;
        }
        repository.findByUsuarioId(evento.usuarioId()).ifPresent(instalacao -> {
            long installationId = instalacao.getInstallationId();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    desinstalar(installationId);
                }
            });
        });
    }

    void desinstalar(long installationId) {
        try {
            client.desinstalar(installationId);
        } catch (RuntimeException e) {
            log.warn("Conta excluída, mas o GitHub App não foi desinstalado (instalação {}): {}",
                    installationId, e.getClass().getSimpleName());
        }
    }
}
