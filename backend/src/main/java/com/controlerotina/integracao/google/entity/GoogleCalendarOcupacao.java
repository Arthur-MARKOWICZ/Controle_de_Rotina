package com.controlerotina.integracao.google.entity;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Minutos ocupados de um dia (BRT) dentro da janela do usuário (V43). */
@Entity
@Table(name = "google_calendar_ocupacao")
@IdClass(GoogleCalendarOcupacao.Id_.class)
public class GoogleCalendarOcupacao {

    public record Id_(UUID conexaoId, LocalDate data) implements Serializable {
    }

    @Id
    @Column(name = "conexao_id")
    private UUID conexaoId;

    @Id
    @Column(name = "data_dia")
    private LocalDate data;

    @Column(nullable = false)
    private int minutos;

    protected GoogleCalendarOcupacao() {
    }

    public GoogleCalendarOcupacao(UUID conexaoId, LocalDate data, int minutos) {
        this.conexaoId = conexaoId;
        this.data = data;
        this.minutos = minutos;
    }

    public LocalDate getData() {
        return data;
    }

    public int getMinutos() {
        return minutos;
    }
}
