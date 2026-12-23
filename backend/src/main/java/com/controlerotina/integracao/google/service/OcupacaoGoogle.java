package com.controlerotina.integracao.google.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.integracao.google.client.CompromissoGoogle;

/** Minutos ocupados por dia BRT: união dos compromissos recortados na janela. */
public final class OcupacaoGoogle {

    private OcupacaoGoogle() {
    }

    /** {@code de} e {@code ate} inclusivos; só aparecem os dias com algum minuto ocupado. */
    public static Map<LocalDate, Integer> minutosPorDia(List<CompromissoGoogle> compromissos, LocalTime inicio,
            LocalTime fim, LocalDate de, LocalDate ate) {
        List<CompromissoGoogle> ordenados = compromissos.stream()
                .sorted(Comparator.comparing(CompromissoGoogle::inicio))
                .toList();
        Map<LocalDate, Integer> porDia = new LinkedHashMap<>();
        for (LocalDate dia = de; !dia.isAfter(ate); dia = dia.plusDays(1)) {
            Instant abre = dia.atTime(inicio).atZone(PeriodoBRT.ZONE).toInstant();
            Instant fecha = dia.atTime(fim).atZone(PeriodoBRT.ZONE).toInstant();
            Duration ocupado = Duration.ZERO;
            Instant coberto = abre;
            for (CompromissoGoogle c : ordenados) {
                Instant comeca = c.inicio().isAfter(coberto) ? c.inicio() : coberto;
                Instant termina = c.fim().isBefore(fecha) ? c.fim() : fecha;
                if (termina.isAfter(comeca)) {
                    ocupado = ocupado.plus(Duration.between(comeca, termina));
                    coberto = termina;
                }
            }
            if (ocupado.toMinutes() > 0) {
                porDia.put(dia, (int) ocupado.toMinutes());
            }
        }
        return porDia;
    }
}
