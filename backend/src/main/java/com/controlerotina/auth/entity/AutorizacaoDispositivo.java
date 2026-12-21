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
@Table(name = "autorizacao_dispositivo")
public class AutorizacaoDispositivo {

    @Id
    private UUID id;

    @Column(name = "device_code_hash", nullable = false, length = 64)
    private String deviceCodeHash;

    @Column(name = "user_code_hash", nullable = false, length = 64)
    private String userCodeHash;

    @Column(name = "rotulo", nullable = false, length = 60)
    private String rotulo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private StatusAutorizacao status;

    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "ultima_consulta_em")
    private Instant ultimaConsultaEm;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AutorizacaoDispositivo() {
    }

    public AutorizacaoDispositivo(UUID id, String deviceCodeHash, String userCodeHash, String rotulo,
            Instant expiresAt, Instant createdAt) {
        this.id = id;
        this.deviceCodeHash = deviceCodeHash;
        this.userCodeHash = userCodeHash;
        this.rotulo = rotulo;
        this.status = StatusAutorizacao.PENDENTE;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getRotulo() {
        return rotulo;
    }

    public StatusAutorizacao getStatus() {
        return status;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
