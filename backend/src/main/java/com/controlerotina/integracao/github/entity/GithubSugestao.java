package com.controlerotina.integracao.github.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Sugestão de issue do GitHub na caixa de entrada do usuário (V33). */
@Entity
@Table(name = "github_sugestao")
public class GithubSugestao {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "projeto_id", nullable = false)
    private UUID projetoId;

    @Column(name = "github_repo", nullable = false, length = 140)
    private String githubRepo;

    @Column(name = "github_issue_numero", nullable = false)
    private int githubIssueNumero;

    @Column(name = "github_issue_id", nullable = false)
    private long githubIssueId;

    @Column(nullable = false, length = 120)
    private String titulo;

    @Column(nullable = false, length = 2000)
    private String corpo;

    @Column(nullable = false, length = 500)
    private String url;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusGithubSugestao status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected GithubSugestao() {
    }

    public GithubSugestao(
            UUID id,
            UUID usuarioId,
            UUID projetoId,
            String githubRepo,
            int githubIssueNumero,
            long githubIssueId,
            String titulo,
            String corpo,
            String url,
            Instant agora
    ) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.projetoId = projetoId;
        this.githubRepo = githubRepo;
        this.githubIssueNumero = githubIssueNumero;
        this.githubIssueId = githubIssueId;
        this.titulo = titulo;
        this.corpo = corpo;
        this.url = url;
        this.status = StatusGithubSugestao.PENDENTE;
        this.createdAt = agora;
        this.updatedAt = agora;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public UUID getProjetoId() {
        return projetoId;
    }

    public String getGithubRepo() {
        return githubRepo;
    }

    public int getGithubIssueNumero() {
        return githubIssueNumero;
    }

    public long getGithubIssueId() {
        return githubIssueId;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getCorpo() {
        return corpo;
    }

    public String getUrl() {
        return url;
    }

    public StatusGithubSugestao getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void marcarAceita(Instant agora) {
        this.status = StatusGithubSugestao.ACEITA;
        this.updatedAt = agora;
    }

    public void marcarDescartada(Instant agora) {
        this.status = StatusGithubSugestao.DESCARTADA;
        this.updatedAt = agora;
    }
}
