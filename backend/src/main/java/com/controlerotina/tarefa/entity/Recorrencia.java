package com.controlerotina.tarefa.entity;

import java.time.Instant;
import java.time.ZonedDateTime;

import com.controlerotina.historico.PeriodoBRT;

public enum Recorrencia {
    DIARIA,
    SEMANAL,
    MENSAL;

    /**
     * Primeiro prazo posterior a {@code agora}, avançando ao menos um período no calendário BRT. Soma sempre a
     * partir do prazo de origem; {@code diaAncora} (só no mensal) preserva o dia 31 depois de um mês curto.
     */
    public Instant proximoPrazo(Instant prazo, int diaAncora, Instant agora) {
        ZonedDateTime origem = prazo.atZone(PeriodoBRT.ZONE);
        Instant proximo;
        int periodos = 0;
        do {
            periodos++;
            proximo = avancar(origem, periodos, diaAncora).toInstant();
        } while (!proximo.isAfter(agora));
        return proximo;
    }

    private ZonedDateTime avancar(ZonedDateTime origem, int periodos, int diaAncora) {
        return switch (this) {
            case DIARIA -> origem.plusDays(periodos);
            case SEMANAL -> origem.plusWeeks(periodos);
            case MENSAL -> {
                ZonedDateTime mes = origem.plusMonths(periodos);
                yield mes.withDayOfMonth(Math.min(diaAncora, mes.toLocalDate().lengthOfMonth()));
            }
        };
    }
}
