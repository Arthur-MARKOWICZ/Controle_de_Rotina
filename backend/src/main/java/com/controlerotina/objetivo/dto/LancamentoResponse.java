package com.controlerotina.objetivo.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.controlerotina.objetivo.entity.ObjetivoLancamento;

/** {@code foraDoPeriodo}: o lançamento existe, mas não conta no período atual da meta. */
public record LancamentoResponse(
        UUID id,
        LocalDate data,
        int valor,
        boolean foraDoPeriodo,
        Instant createdAt,
        Instant updatedAt
) {
    public static LancamentoResponse from(ObjetivoLancamento lancamento, boolean foraDoPeriodo) {
        return new LancamentoResponse(
                lancamento.getId(),
                lancamento.getData(),
                lancamento.getValor(),
                foraDoPeriodo,
                lancamento.getCreatedAt(),
                lancamento.getUpdatedAt()
        );
    }
}
