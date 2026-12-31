package com.controlerotina.objetivo.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

/**
 * {@code avanco} pode passar de {@code valor}; {@code percentual} vai de 0 a 100.
 * {@code habitoId} e {@code habitoTitulo} só existem na fonte {@code HABITO}; {@code ritmo}, só com
 * início e prazo, a partir do início.
 */
public record ObjetivoAlvoResponse(
        int valor,
        String unidade,
        FonteAlvo fonte,
        @Nullable UUID habitoId,
        @Nullable String habitoTitulo,
        boolean habitoExcluido,
        long avanco,
        int percentual,
        @Nullable RitmoResponse ritmo
) {
}
