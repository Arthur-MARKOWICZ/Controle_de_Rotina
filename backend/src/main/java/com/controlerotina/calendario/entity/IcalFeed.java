package com.controlerotina.calendario.entity;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** O JPA só lê: gravações são queries diretas do repositório, para não regravar um token já trocado. */
@Entity
@Table(name = "ical_feed")
public class IcalFeed {

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "inicio_dia")
    private LocalTime inicioDia;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected IcalFeed() {
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public LocalTime getInicioDia() {
        return inicioDia;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
