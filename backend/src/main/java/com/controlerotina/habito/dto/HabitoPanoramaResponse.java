package com.controlerotina.habito.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.controlerotina.habito.entity.TipoHabito;

public record HabitoPanoramaResponse(
        UUID id,
        String titulo,
        TipoHabito tipo,
        @Nullable Integer aderencia14d,
        @Nullable Integer aderenciaAnterior14d,
        int streakAtual,
        int melhorStreak,
        int diasSemCumprimento,
        ClassificacaoHabito classificacao
) {
}
