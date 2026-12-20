package com.controlerotina.projeto.entity;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "projeto")
public class Projeto {

    /** Mesmo formato da V30/V32: {@code dono/repo} em minúsculas. */
    private static final Pattern REPO_GITHUB = Pattern.compile("^[a-z0-9._-]+/[a-z0-9._-]+$");

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(length = 500)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusProjeto status;

    @Column(nullable = false)
    private int ordem;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "github_repo_id")
    private Long githubRepoId;

    @Column(name = "github_repo", length = 140)
    private String githubRepo;

    @Column(name = "github_criar_tarefa_auto", nullable = false)
    private boolean githubCriarTarefaAuto;

    @Column(name = "github_criar_issue_auto", nullable = false)
    private boolean githubCriarIssueAuto;

    protected Projeto() {
    }

    public Projeto(
            UUID id,
            UUID usuarioId,
            String nome,
            String descricao,
            StatusProjeto status,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.nome = nome;
        this.descricao = descricao;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getNome() {
        return nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public StatusProjeto getStatus() {
        return status;
    }

    public int getOrdem() {
        return ordem;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getGithubRepoId() {
        return githubRepoId;
    }

    public String getGithubRepo() {
        return githubRepo;
    }

    public boolean isGithubCriarTarefaAuto() {
        return githubCriarTarefaAuto;
    }

    public boolean isGithubCriarIssueAuto() {
        return githubCriarIssueAuto;
    }

    /** Ligar exige repo ligado (o banco também confere, na CHECK da V39); desligar é sempre permitido. */
    public void definirSyncGithub(boolean criarTarefa, boolean criarIssue, Instant updatedAt) {
        if ((criarTarefa || criarIssue) && githubRepoId == null) {
            throw new IllegalStateException("Projeto sem repositório do GitHub ligado");
        }
        this.githubCriarTarefaAuto = criarTarefa;
        this.githubCriarIssueAuto = criarIssue;
        this.updatedAt = updatedAt;
    }

    /** Liga o projeto ao repo (substitui o anterior). Valida antes do banco; nada muda se for inválido. */
    public void ligarRepoGithub(long repoId, String repo, Instant updatedAt) {
        if (repoId < 1) {
            throw new IllegalArgumentException("Id de repositório GitHub inválido: " + repoId);
        }
        String normalizado = repo == null ? null : repo.trim().toLowerCase(Locale.ROOT);
        if (normalizado == null || !REPO_GITHUB.matcher(normalizado).matches()) {
            throw new IllegalArgumentException("Repositório GitHub inválido: " + repo);
        }
        this.githubRepoId = repoId;
        this.githubRepo = normalizado;
        this.updatedAt = updatedAt;
    }

    public void desligarRepoGithub(Instant updatedAt) {
        this.githubRepoId = null;
        this.githubRepo = null;
        this.githubCriarTarefaAuto = false;
        this.githubCriarIssueAuto = false;
        this.updatedAt = updatedAt;
    }

    public void definirOrdem(int ordem, Instant updatedAt) {
        this.ordem = ordem;
        this.updatedAt = updatedAt;
    }

    public void atualizar(String nome, String descricao, Instant updatedAt) {
        if (nome != null) {
            this.nome = nome;
        }
        if (descricao != null) {
            this.descricao = descricao.isBlank() ? null : descricao;
        }
        this.updatedAt = updatedAt;
    }

    public void arquivar(Instant updatedAt) {
        this.status = StatusProjeto.ARQUIVADO;
        this.updatedAt = updatedAt;
    }

    public void reativar(Instant updatedAt) {
        this.status = StatusProjeto.ATIVO;
        this.updatedAt = updatedAt;
    }
}
