package com.controlerotina.objetivo.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Avanço lançado à mão numa meta. O id vem do cliente, para a repetição não duplicar. */
@Entity
@Table(name = "objetivo_lancamento")
public class ObjetivoLancamento {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "objetivo_id", nullable = false)
    private UUID objetivoId;

    @Column(nullable = false)
    private LocalDate data;

    @Column(nullable = false)
    private int valor;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ObjetivoLancamento() {
    }

    public ObjetivoLancamento(UUID id, UUID usuarioId, UUID objetivoId, LocalDate data, int valor, Instant createdAt) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.objetivoId = objetivoId;
        this.data = data;
        this.valor = valor;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public UUID getObjetivoId() {
        return objetivoId;
    }

    public LocalDate getData() {
        return data;
    }

    public int getValor() {
        return valor;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void corrigir(LocalDate data, int valor, Instant agora) {
        this.data = data;
        this.valor = valor;
        this.updatedAt = agora;
    }
}
