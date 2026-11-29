package com.controlerotina.integracao.github.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import com.controlerotina.integracao.IntegracaoStateService;
import com.controlerotina.integracao.github.GithubAppProperties;
import com.controlerotina.integracao.github.client.GithubAppClient;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubIndisponivelException;

/** Ordem e atomicidade do desconectar: GitHub primeiro; limpeza dos projetos e delete na mesma transação. */
class IntegracaoGithubServiceDesconectarTest {

    private static final Instant AGORA = Instant.parse("2026-11-26T03:00:00Z");
    private static final UUID USUARIO = UUID.randomUUID();

    private GithubInstalacaoRepository repository;
    private GithubAppClient client;
    private ProjetoRepository projetoRepository;
    private PlatformTransactionManager tm;
    private TransactionStatus status;
    private IntegracaoGithubService service;
    private GithubInstalacao instalacao;

    @BeforeEach
    void setUp() {
        repository = mock(GithubInstalacaoRepository.class);
        client = mock(GithubAppClient.class);
        projetoRepository = mock(ProjetoRepository.class);
        tm = mock(PlatformTransactionManager.class);
        status = mock(TransactionStatus.class);
        when(tm.getTransaction(any())).thenReturn(status);
        when(client.disponivel()).thenReturn(true);
        service = new IntegracaoGithubService(repository, client, mock(GithubAppProperties.class),
                mock(IntegracaoStateService.class), projetoRepository, tm, Clock.fixed(AGORA, ZoneOffset.UTC));
        instalacao = new GithubInstalacao(UUID.randomUUID(), USUARIO, 123L, "fulano", AGORA);
        when(repository.findByUsuarioId(USUARIO)).thenReturn(Optional.of(instalacao));
    }

    @Test
    void deveDesinstalarEDepoisLimparProjetosEApagarNaMesmaTransacao() {
        service.desconectar(USUARIO);

        InOrder ordem = inOrder(client, tm, projetoRepository, repository);
        ordem.verify(client).desinstalar(123L);
        ordem.verify(tm).getTransaction(any());
        ordem.verify(projetoRepository).desligarReposGithub(USUARIO, AGORA);
        ordem.verify(repository).delete(instalacao);
        ordem.verify(tm).commit(status);
    }

    @Test
    void falhaAoApagarVinculoDeveFazerRollbackDaLimpezaDosProjetos() {
        doThrow(new IllegalStateException("banco caiu")).when(repository).delete(instalacao);

        assertThatThrownBy(() -> service.desconectar(USUARIO)).isInstanceOf(IllegalStateException.class);

        verify(tm).rollback(status);
        verify(tm, never()).commit(any());
    }

    @Test
    void falhaDoGithubNaoDeveAbrirTransacao() {
        when(client.desinstalar(123L)).thenThrow(new GithubIndisponivelException());

        assertThatThrownBy(() -> service.desconectar(USUARIO)).isInstanceOf(GithubIndisponivelException.class);

        verify(tm, never()).getTransaction(any());
        verify(projetoRepository, never()).desligarReposGithub(any(), any());
    }
}
