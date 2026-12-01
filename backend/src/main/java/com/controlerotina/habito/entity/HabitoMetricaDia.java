package com.controlerotina.habito.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "habito_metrica_dia",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_habito_metrica_dia_habito_data",
                columnNames = {"habito_id", "data"}
        )
)
public class HabitoMetricaDia {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(name = "habito_id", nullable = false)
    private UUID habitoId;

    @Column(nullable = false)
    private LocalDate data;

    @Column(nullable = false)
    private int valor;

    @Column(name = "meta_dia", nullable = false)
    private int metaDia;

    @Column(nullable = false)
    private int xp;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HabitoMetricaDia() {
    }

    public HabitoMetricaDia(UUID id, UUID usuarioId, UUID habitoId, LocalDate data, int metaDia, Instant agora) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.habitoId = habitoId;
        this.data = data;
        this.valor = 0;
        this.metaDia = metaDia;
        this.xp = 0;
        this.createdAt = agora;
        this.updatedAt = agora;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public UUID getHabitoId() {
        return habitoId;
    }

    public LocalDate getData() {
        return data;
    }

    public int getValor() {
        return valor;
    }

    public int getMetaDia() {
        return metaDia;
    }

    public int getXp() {
        return xp;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void atualizar(int valor, int xp, Instant agora) {
        this.valor = valor;
        this.xp = xp;
        this.updatedAt = agora;
    }
}
