package com.controlerotina.marco.dto;

import java.time.LocalDate;
import java.util.List;

/** {@code total} soma todo o histórico; {@code semanas} traz só as últimas encerradas. */
public record SemanasCumpridasResponse(int total, List<SemanaCumprida> semanas) {

    public record SemanaCumprida(LocalDate inicio, boolean cumprida) {
    }
}
