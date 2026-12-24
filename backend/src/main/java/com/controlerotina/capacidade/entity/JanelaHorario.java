package com.controlerotina.capacidade.entity;

import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Faixa de horário (BRT) em que o usuário está disponível num dia da semana. */
@Entity
@Table(name = "janela_horario")
public class JanelaHorario {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "dia_semana", nullable = false, length = 20)
    private DiaSemana diaSemana;

    @Column(nullable = false)
    @JdbcTypeCode(SqlTypes.LOCAL_TIME) // hora de parede: fora do time_zone=UTC
    private LocalTime inicio;

    @Column(nullable = false)
    @JdbcTypeCode(SqlTypes.LOCAL_TIME) // hora de parede: fora do time_zone=UTC
    private LocalTime fim;

    protected JanelaHorario() {
    }

    public JanelaHorario(UUID id, UUID usuarioId, DiaSemana diaSemana, LocalTime inicio, LocalTime fim) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.diaSemana = diaSemana;
        this.inicio = inicio;
        this.fim = fim;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public DiaSemana getDiaSemana() {
        return diaSemana;
    }

    public LocalTime getInicio() {
        return inicio;
    }

    public LocalTime getFim() {
        return fim;
    }
}
