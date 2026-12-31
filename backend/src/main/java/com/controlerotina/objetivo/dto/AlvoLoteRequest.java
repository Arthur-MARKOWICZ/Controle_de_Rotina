package com.controlerotina.objetivo.dto;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Alvo de uma meta do lote. Com {@code somarDoHabito}, a fonte é o hábito da própria meta, que pode ainda
 * não existir, e a {@code unidade} é ignorada.
 */
public record AlvoLoteRequest(
        @JsonDeserialize(using = InteiroEstrito.class)
        @Nullable
        Integer valor,

        @Nullable
        String unidade,

        @Nullable
        Boolean somarDoHabito
) {
}
