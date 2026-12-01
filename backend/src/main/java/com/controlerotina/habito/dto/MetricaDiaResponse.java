package com.controlerotina.habito.dto;

import java.time.LocalDate;
import java.util.UUID;

import com.controlerotina.habito.entity.EstadoMetricaDia;
import com.controlerotina.xp.dto.XpProgressoResponse;

/** Estado do dia de um hábito de métrica após um lançamento ou valor absoluto. */
public record MetricaDiaResponse(
        UUID habitoId,
        LocalDate data,
        int valor,
        int metaDia,
        EstadoMetricaDia estado,
        boolean superou,
        int xpDoDia,
        int xpAnterior,
        int streakAtual,
        int melhorStreak,
        XpProgressoResponse progresso
) {
}
