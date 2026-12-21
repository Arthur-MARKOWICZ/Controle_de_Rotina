package com.controlerotina.auth.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "refresh_token")
public class RefreshToken {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "lembrar", nullable = false)
    private boolean lembrar;

    @Enumerated(EnumType.STRING)
    @Column(name = "origem", nullable = false, length = 8)
    private OrigemSessao origem = OrigemSessao.WEB;

    @Column(name = "rotulo", length = 60)
    private String rotulo;

    @Column(name = "agente_id")
    private UUID agenteId;

    @Column(name = "ultimo_uso_em")
    private Instant ultimoUsoEm;

    protected RefreshToken() {
    }

    public RefreshToken(UUID id, UUID usuarioId, String tokenHash, Instant expiresAt, Instant createdAt, boolean lembrar) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.lembrar = lembrar;
    }

    /** Sessão de agente MCP: sempre longa (lembrar), identificada por rótulo e agenteId estável na rotação. */
    public static RefreshToken paraAgente(UUID id, UUID usuarioId, String tokenHash, Instant expiresAt,
            Instant createdAt, String rotulo, UUID agenteId) {
        RefreshToken token = new RefreshToken(id, usuarioId, tokenHash, expiresAt, createdAt, true);
        token.origem = OrigemSessao.MCP;
        token.rotulo = rotulo;
        token.agenteId = agenteId;
        return token;
    }

    public OrigemSessao getOrigem() {
        return origem;
    }

    public String getRotulo() {
        return rotulo;
    }

    public UUID getAgenteId() {
        return agenteId;
    }

    public Instant getUltimoUsoEm() {
        return ultimoUsoEm;
    }

    public void registrarUso(Instant agora) {
        this.ultimoUsoEm = agora;
    }

    public boolean isLembrar() {
        return lembrar;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isAtivo(Instant agora) {
        return revokedAt == null && expiresAt.isAfter(agora);
    }

    public void revogar(Instant agora) {
        this.revokedAt = agora;
    }
}
