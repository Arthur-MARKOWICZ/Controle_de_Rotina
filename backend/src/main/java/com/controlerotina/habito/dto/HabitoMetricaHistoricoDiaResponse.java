package com.controlerotina.habito.dto;

import java.time.LocalDate;

import com.controlerotina.habito.entity.EstadoMetricaDia;

public record HabitoMetricaHistoricoDiaResponse(
        LocalDate data,
        int valor,
        int metaDia,
        EstadoMetricaDia estado,
        boolean superou,
        int xp
) {
}
