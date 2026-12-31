package com.controlerotina.objetivo.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Alvo da meta: valor e uma única fonte, {@code unidade} (lançamento à mão) ou {@code habitoId} (soma do
 * hábito de métrica). A validação é feita no service, para responder "Alvo inválido".
 */
public record AlvoRequest(
        @JsonDeserialize(using = InteiroEstrito.class)
        @Nullable
        Integer valor,

        @Nullable
        String unidade,

        @Nullable
        UUID habitoId
) {
    public AlvoRequest {
        if (unidade != null) {
            unidade = unidade.trim();
        }
    }
}
