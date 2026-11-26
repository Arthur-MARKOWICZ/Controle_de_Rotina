package com.controlerotina.integracao.github.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Instalação do GitHub App ligada a um usuário (V31). */
@Entity
@Table(name = "github_instalacao")
public class GithubInstalacao {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "installation_id", nullable = false)
    private long installationId;

    @Column(nullable = false, length = 100)
    private String conta;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected GithubInstalacao() {
    }

    public GithubInstalacao(UUID id, UUID usuarioId, long installationId, String conta, Instant createdAt) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.installationId = installationId;
        this.conta = conta;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public long getInstallationId() {
        return installationId;
    }

    public String getConta() {
        return conta;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
