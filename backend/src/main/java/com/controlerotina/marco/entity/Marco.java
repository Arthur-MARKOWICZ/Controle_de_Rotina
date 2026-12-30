package com.controlerotina.marco.entity;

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

/** Marco já concedido. Imutável: só é gravado por {@code MarcoRepository.concederSeNovo}. */
@Entity
@Table(name = "marco")
public class Marco {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoMarco tipo;

    /** Nulo nos marcos de semanas. */
    @Column(name = "objetivo_id")
    private @Nullable UUID objetivoId;

    /** Semanas ou horas, conforme o tipo. */
    @Column(nullable = false)
    private int limite;

    @Column(name = "alcancado_em", nullable = false)
    private LocalDate alcancadoEm;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Marco() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public TipoMarco getTipo() {
        return tipo;
    }

    public @Nullable UUID getObjetivoId() {
        return objetivoId;
    }

    public int getLimite() {
        return limite;
    }

    public LocalDate getAlcancadoEm() {
        return alcancadoEm;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
