package com.controlerotina.habito.dto;

import org.jspecify.annotations.Nullable;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import com.controlerotina.habito.entity.EstadoMetricaDia;
import com.controlerotina.habito.entity.TipoHabito;

/**
 * Hábito no dia. {@code duracaoMinutos} é nulo em {@code METRICA}; os campos de métrica
 * ({@code unidade} .. {@code xpDoDia}) são nulos em {@code TEMPO}.
 */
public record HabitoDoDiaResponse(
        UUID id,
        String titulo,
        TipoHabito tipo,
        @Nullable Integer duracaoMinutos,
        @Nullable LocalTime horarioPreferencial,
        List<Integer> lembretesMinutosAntes,
        int streakAtual,
        boolean cumprido,
        boolean noPlanoAprovado,
        @Nullable SlotExecucaoHabitoResponse execucaoAvulsa,
        @Nullable SlotExecucaoHabitoResponse execucaoNoPlano,
        @Nullable String unidade,
        @Nullable Integer metaDiaria,
        @Nullable Integer valor,
        @Nullable EstadoMetricaDia estado,
        @Nullable Boolean superou,
        @Nullable Integer xpDoDia
) {
}
