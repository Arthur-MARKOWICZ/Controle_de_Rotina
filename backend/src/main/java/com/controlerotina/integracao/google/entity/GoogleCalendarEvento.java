package com.controlerotina.integracao.google.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Último estado enviado ao Google para uma tarefa: um evento por tarefa (PK = {@code tarefa_id}, V35). */
@Entity
@Table(name = "google_calendar_evento")
public class GoogleCalendarEvento {

    @Id
    @Column(name = "tarefa_id")
    private UUID tarefaId;

    @Column(name = "conexao_id", nullable = false)
    private UUID conexaoId;

    @Column(name = "data_dia", nullable = false)
    private LocalDate dataDia;

    @Column(nullable = false)
    private String titulo;

    @Column(name = "sincronizado_em", nullable = false)
    private Instant sincronizadoEm;

    protected GoogleCalendarEvento() {
    }

    public GoogleCalendarEvento(UUID tarefaId, UUID conexaoId, LocalDate dataDia, String titulo,
            Instant sincronizadoEm) {
        this.tarefaId = tarefaId;
        this.conexaoId = conexaoId;
        this.dataDia = dataDia;
        this.titulo = titulo;
        this.sincronizadoEm = sincronizadoEm;
    }

    public void atualizar(LocalDate dataDia, String titulo, Instant sincronizadoEm) {
        this.dataDia = dataDia;
        this.titulo = titulo;
        this.sincronizadoEm = sincronizadoEm;
    }

    public UUID getTarefaId() {
        return tarefaId;
    }

    public UUID getConexaoId() {
        return conexaoId;
    }

    public LocalDate getDataDia() {
        return dataDia;
    }

    public String getTitulo() {
        return titulo;
    }

    public Instant getSincronizadoEm() {
        return sincronizadoEm;
    }
}
