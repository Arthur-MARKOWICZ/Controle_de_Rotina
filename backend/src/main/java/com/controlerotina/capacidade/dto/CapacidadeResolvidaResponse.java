package com.controlerotina.capacidade.dto;

import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

import com.controlerotina.capacidade.entity.OrigemCapacidade;

public record CapacidadeResolvidaResponse(
        LocalDate data,
        @Nullable Integer horas,
        OrigemCapacidade origem,
        int minutosOcupados,
        int minutosForaDasJanelas
) {
    /** Declarada menos a ocupação e o que não cabe nas janelas, nunca negativa; o que o plano e o calendário usam. */
    public int minutosDisponiveis() {
        return horas == null ? 0 : Math.max(0, horas * 60 - minutosOcupados - minutosForaDasJanelas);
    }
}
