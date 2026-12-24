package com.controlerotina.execucao.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "execucao_pausa")
public class ExecucaoPausa {

    @Id
    private UUID id;

    @Column(name = "execucao_id", nullable = false)
    private UUID execucaoId;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "iniciado_em", nullable = false)
    private Instant iniciadoEm;

    @Column(name = "encerrado_em")
    private Instant encerradoEm;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExecucaoPausa() {
    }

    public ExecucaoPausa(
            UUID id,
            UUID execucaoId,
            UUID usuarioId,
            Instant iniciadoEm,
            Instant encerradoEm,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.execucaoId = execucaoId;
        this.usuarioId = usuarioId;
        this.iniciadoEm = iniciadoEm;
        this.encerradoEm = encerradoEm;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static ExecucaoPausa abrir(UUID id, UUID execucaoId, UUID usuarioId, Instant agora) {
        return new ExecucaoPausa(id, execucaoId, usuarioId, agora, null, agora, agora);
    }

    public UUID getId() {
        return id;
    }

    public UUID getExecucaoId() {
        return execucaoId;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public Instant getIniciadoEm() {
        return iniciadoEm;
    }

    public Instant getEncerradoEm() {
        return encerradoEm;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isAberta() {
        return encerradoEm == null;
    }

    public void encerrar(Instant agora) {
        this.encerradoEm = agora;
        this.updatedAt = agora;
    }
}
