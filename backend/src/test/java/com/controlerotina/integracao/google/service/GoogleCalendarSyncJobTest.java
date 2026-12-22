package com.controlerotina.integracao.google.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import com.controlerotina.integracao.google.ChaveGoogleTeste;
import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;
import com.controlerotina.integracao.google.repository.GoogleCalendarConexaoRepository;

class GoogleCalendarSyncJobTest {

    private final GoogleCalendarConexaoRepository repository = mock(GoogleCalendarConexaoRepository.class);
    private final GoogleCalendarSyncService sync = mock(GoogleCalendarSyncService.class);
    private final UUID u1 = UUID.randomUUID();
    private final UUID u2 = UUID.randomUUID();

    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();

    private GoogleCalendarSyncJob job(GoogleCalendarProperties props) {
        return new GoogleCalendarSyncJob(props, repository, sync, Duration.ZERO, meterRegistry);
    }

    private GoogleCalendarConexao conexao(UUID usuario) {
        return new GoogleCalendarConexao(UUID.randomUUID(), usuario, "cal", "c", Instant.parse("2026-12-01T12:00:00Z"));
    }

    @Test
    void deveSincronizarCadaConexaoAtivaUmaVez() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA))
                .thenReturn(List.of(conexao(u1), conexao(u2)));

        job(ChaveGoogleTeste.properties()).sincronizarTodas();

        verify(sync).sincronizar(u1);
        verify(sync).sincronizar(u2);
    }

    @Test
    void falhaEmUmaConexaoNaoDeveImpedirAOutra() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA))
                .thenReturn(List.of(conexao(u1), conexao(u2)));
        doThrow(new IllegalStateException("x")).when(sync).sincronizar(u1);

        assertThatCode(() -> job(ChaveGoogleTeste.properties()).sincronizarTodas()).doesNotThrowAnyException();

        verify(sync).sincronizar(u2);
    }

    @Test
    void semConfiguracaoNaoDeveFazerNada() {
        job(new GoogleCalendarProperties("", "", "", "", "a", "b", "c", "d")).sincronizarTodas();

        verifyNoInteractions(repository, sync);
    }

    @Test
    void semConexoesNaoDeveChamarASincronizacao() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA)).thenReturn(List.of());

        job(ChaveGoogleTeste.properties()).sincronizarTodas();

        verify(sync, never()).sincronizar(any());
    }

    @Test
    void deveConsultarSomenteConexoesAtivasIgnorandoRevogadas() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA)).thenReturn(List.of(conexao(u1)));

        job(ChaveGoogleTeste.properties()).sincronizarTodas();

        verify(repository).findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA);
        verify(repository, never()).findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.REVOGADA);
    }

    @Test
    void falhaAoListarConexoesNaoDevePropagar() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA))
                .thenThrow(new IllegalStateException("banco"));

        assertThatCode(() -> job(ChaveGoogleTeste.properties()).sincronizarTodas()).doesNotThrowAnyException();

        verifyNoInteractions(sync);
    }

    @Test
    void todasFalhandoNaoDevePropagar() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA))
                .thenReturn(List.of(conexao(u1), conexao(u2)));
        doThrow(new IllegalStateException("x")).when(sync).sincronizar(any());

        assertThatCode(() -> job(ChaveGoogleTeste.properties()).sincronizarTodas()).doesNotThrowAnyException();

        verify(sync).sincronizar(u1);
        verify(sync).sincronizar(u2);
    }
    @Test
    void deveExporContadorDeFalhasZeradoNaSubida() {
        job(ChaveGoogleTeste.properties());

        assertThat(falhas()).isZero();
    }

    @Test
    void deveContarFalhaDeUmaConexaoESincronizarAOutra() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA))
                .thenReturn(List.of(conexao(u1), conexao(u2)));
        doThrow(new IllegalStateException("x")).when(sync).sincronizar(u1);

        job(ChaveGoogleTeste.properties()).sincronizarTodas();

        assertThat(falhas()).isEqualTo(1);
        verify(sync).sincronizar(u2);
    }

    @Test
    void deveContarUmaFalhaPorConexaoQueFalha() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA))
                .thenReturn(List.of(conexao(u1), conexao(u2)));
        doThrow(new IllegalStateException("x")).when(sync).sincronizar(any());

        job(ChaveGoogleTeste.properties()).sincronizarTodas();

        assertThat(falhas()).isEqualTo(2);
    }

    @Test
    void deveContarFalhaAoListarConexoes() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA))
                .thenThrow(new IllegalStateException("banco"));

        job(ChaveGoogleTeste.properties()).sincronizarTodas();

        assertThat(falhas()).isEqualTo(1);
        verifyNoInteractions(sync);
    }

    @Test
    void naoDeveContarFalhaQuandoGoogleIndisponivel() {
        job(new GoogleCalendarProperties("", "", "", "", "a", "b", "c", "d")).sincronizarTodas();

        assertThat(falhas()).isZero();
        verifyNoInteractions(repository, sync);
    }

    @Test
    void naoDeveContarFalhaQuandoTudoSincroniza() {
        when(repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA)).thenReturn(List.of(conexao(u1)));

        job(ChaveGoogleTeste.properties()).sincronizarTodas();

        assertThat(falhas()).isZero();
    }

    private double falhas() {
        return meterRegistry.get("rotina.job.falhas").tag("job", "google-calendar-sync").counter().count();
    }

}
