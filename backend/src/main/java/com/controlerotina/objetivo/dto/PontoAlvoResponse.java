package com.controlerotina.objetivo.dto;

import java.time.LocalDate;

/** Um dia com avanço no alvo e o acumulado até ele (inclusive), na unidade do alvo. */
public record PontoAlvoResponse(
        LocalDate data,
        long valorNoDia,
        long acumulado
) {
}
