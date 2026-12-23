package com.controlerotina.integracao.slack.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Conexão do usuário com um workspace do Slack (V41). {@code canal} nulo = mensagem direta. */
@Entity
@Table(name = "slack_conexao")
public class SlackConexao {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "team_id", nullable = false)
    private String teamId;

    @Column(name = "slack_user_id", nullable = false)
    private String slackUserId;

    /** Bot token cifrado. Nunca sai em DTO, log ou export. */
    @Column(name = "bot_token_cifrado", nullable = false)
    private String botTokenCifrado;

    @Column
    private @Nullable String canal;

    @Column(name = "canal_id")
    private @Nullable String canalId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoConexaoSlack situacao;

    @Column(name = "erro_envio")
    private @Nullable String erroEnvio;

    /** Só o UPDATE condicional do repositório o escreve. */
    @Column(name = "ultimo_envio", updatable = false)
    private @Nullable LocalDate ultimoEnvio;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SlackConexao() {
    }

    public SlackConexao(UUID id, UUID usuarioId, String teamId, String slackUserId, String botTokenCifrado,
            Instant createdAt) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.createdAt = createdAt;
        reativar(teamId, slackUserId, botTokenCifrado);
    }

    /** Conexão nova ou reconexão: volta a {@code ATIVA}; o destino só se mantém no mesmo workspace. */
    public void reativar(String teamId, String slackUserId, String botTokenCifrado) {
        if (!teamId.equals(this.teamId)) {
            this.canal = null;
            this.canalId = null;
        }
        this.teamId = teamId;
        this.slackUserId = slackUserId;
        this.botTokenCifrado = botTokenCifrado;
        this.situacao = SituacaoConexaoSlack.ATIVA;
        this.erroEnvio = null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getSlackUserId() {
        return slackUserId;
    }

    public String getBotTokenCifrado() {
        return botTokenCifrado;
    }

    public @Nullable String getCanal() {
        return canal;
    }

    public @Nullable String getCanalId() {
        return canalId;
    }

    public SituacaoConexaoSlack getSituacao() {
        return situacao;
    }

    public @Nullable String getErroEnvio() {
        return erroEnvio;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
