package com.controlerotina.objetivo.entity;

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

@Entity
@Table(name = "objetivo")
public class Objetivo {

    public static final int ALVO_VALOR_MAXIMO = 10_000_000;
    public static final int ALVO_UNIDADE_MAXIMA = 30;

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(nullable = false, length = 80)
    private String titulo;

    @Column(length = 500)
    private String descricao;

    @Column
    private LocalDate inicio;

    @Column
    private LocalDate prazo;

    @Column(name = "alvo_valor")
    private Integer alvoValor;

    @Column(name = "alvo_unidade", length = ALVO_UNIDADE_MAXIMA)
    private String alvoUnidade;

    /** Preenchido: o alvo é somado deste hábito de métrica, e a unidade é a dele. */
    @Column(name = "alvo_habito_id")
    private UUID alvoHabitoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusObjetivo status;

    @Column(name = "concluido_em")
    private Instant concluidoEm;

    @Column(name = "arquivado_em")
    private Instant arquivadoEm;

    /** Coluna gerada pelo banco: {@code COALESCE(concluido_em, arquivado_em)}. Só leitura, usada para ordenar. */
    @Column(name = "encerrado_em", insertable = false, updatable = false)
    private Instant encerradoEm;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Objetivo() {
    }

    public Objetivo(
            UUID id,
            UUID usuarioId,
            String titulo,
            String descricao,
            LocalDate prazo,
            Instant createdAt
    ) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.titulo = titulo;
        this.descricao = descricao;
        this.prazo = prazo;
        this.status = StatusObjetivo.ATIVO;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getDescricao() {
        return descricao;
    }

    public @Nullable LocalDate getInicio() {
        return inicio;
    }

    /** Define ou remove ({@code null}) o início. A coerência com o prazo é conferida no service. */
    public void definirInicio(@Nullable LocalDate inicio) {
        this.inicio = inicio;
    }

    public @Nullable Integer getAlvoValor() {
        return alvoValor;
    }

    public @Nullable String getAlvoUnidade() {
        return alvoUnidade;
    }

    public @Nullable UUID getAlvoHabitoId() {
        return alvoHabitoId;
    }

    /** Define o alvo (com unidade ou hábito, nunca os dois), ou o remove com tudo nulo. */
    public void definirAlvo(@Nullable Integer valor, @Nullable String unidade, @Nullable UUID habitoId) {
        this.alvoValor = valor;
        this.alvoUnidade = unidade;
        this.alvoHabitoId = habitoId;
    }

    public LocalDate getPrazo() {
        return prazo;
    }

    public StatusObjetivo getStatus() {
        return status;
    }

    public Instant getConcluidoEm() {
        return concluidoEm;
    }

    public Instant getArquivadoEm() {
        return arquivadoEm;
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

    public void atualizar(
            String titulo,
            String descricao,
            boolean prazoPresente,
            LocalDate prazo,
            Instant updatedAt
    ) {
        if (titulo != null) {
            this.titulo = titulo;
        }
        if (descricao != null) {
            this.descricao = descricao.isBlank() ? null : descricao;
        }
        if (prazoPresente) {
            this.prazo = prazo;
        }
        this.updatedAt = updatedAt;
    }

    public void concluir(Instant agora) {
        this.status = StatusObjetivo.CONCLUIDO;
        this.concluidoEm = agora;
        this.updatedAt = agora;
    }

    public void arquivar(Instant agora) {
        this.status = StatusObjetivo.ARQUIVADO;
        this.arquivadoEm = agora;
        this.updatedAt = agora;
    }

    public void reabrir(Instant agora) {
        this.status = StatusObjetivo.ATIVO;
        this.concluidoEm = null;
        this.arquivadoEm = null;
        this.updatedAt = agora;
    }
}
