package com.controlerotina.integracao.google.entity;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Conexão do usuário com o Google Calendar e o calendário dedicado dele (V35). */
@Entity
@Table(name = "google_calendar_conexao")
public class GoogleCalendarConexao {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "calendar_id", nullable = false)
    private String calendarId;

    /** Refresh token cifrado ({@code TokenCifrador}). Nunca sai em DTO, log ou export. */
    @Column(name = "refresh_token_cifrado", nullable = false)
    private String refreshTokenCifrado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoConexaoGoogle situacao;

    /** Lease da sincronização; só o UPDATE condicional do repositório a escreve. */
    @Column(name = "sincronizando_ate")
    private @Nullable Instant sincronizandoAte;

    /** O Google concedeu a leitura da agenda principal. */
    @Column(name = "permissao_agenda", nullable = false)
    private boolean permissaoAgenda;

    /** Janela diária (BRT) do desconto; as duas nulas = desativado. */
    @Column(name = "ocupacao_inicio")
    private @Nullable LocalTime ocupacaoInicio;

    @Column(name = "ocupacao_fim")
    private @Nullable LocalTime ocupacaoFim;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected GoogleCalendarConexao() {
    }

    public GoogleCalendarConexao(UUID id, UUID usuarioId, String calendarId, String refreshTokenCifrado,
            Instant createdAt) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.calendarId = calendarId;
        this.refreshTokenCifrado = refreshTokenCifrado;
        this.situacao = SituacaoConexaoGoogle.ATIVA;
        this.createdAt = createdAt;
    }

    public void revogar() {
        this.situacao = SituacaoConexaoGoogle.REVOGADA;
    }

    public void concederPermissaoAgenda() {
        this.permissaoAgenda = true;
    }

    public void definirJanela(LocalTime inicio, LocalTime fim) {
        this.ocupacaoInicio = inicio;
        this.ocupacaoFim = fim;
    }

    public void removerJanela() {
        this.ocupacaoInicio = null;
        this.ocupacaoFim = null;
    }

    /** Reconexão: novo token e calendário, conexão volta a {@code ATIVA}; a permissão vem do novo consentimento. */
    public void reativar(String calendarId, String refreshTokenCifrado) {
        this.calendarId = calendarId;
        this.refreshTokenCifrado = refreshTokenCifrado;
        this.situacao = SituacaoConexaoGoogle.ATIVA;
        this.permissaoAgenda = false;
    }

    public void trocarCalendario(String calendarId) {
        this.calendarId = calendarId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getCalendarId() {
        return calendarId;
    }

    public String getRefreshTokenCifrado() {
        return refreshTokenCifrado;
    }

    public SituacaoConexaoGoogle getSituacao() {
        return situacao;
    }

    public @Nullable Instant getSincronizandoAte() {
        return sincronizandoAte;
    }

    public boolean isPermissaoAgenda() {
        return permissaoAgenda;
    }

    public @Nullable LocalTime getOcupacaoInicio() {
        return ocupacaoInicio;
    }

    public @Nullable LocalTime getOcupacaoFim() {
        return ocupacaoFim;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
