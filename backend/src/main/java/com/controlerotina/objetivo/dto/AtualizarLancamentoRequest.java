package com.controlerotina.objetivo.dto;

import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonDeserialize;

/** Campo ausente mantém o valor atual. */
public record AtualizarLancamentoRequest(
        @Nullable
        LocalDate data,

        @JsonDeserialize(using = InteiroEstrito.class)
        @Nullable
        Integer valor
) {
}
