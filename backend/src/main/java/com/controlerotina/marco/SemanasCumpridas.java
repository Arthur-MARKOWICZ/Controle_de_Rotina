package com.controlerotina.marco;

import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.controlerotina.historico.PeriodoBRT;

/** Regra da semana cumprida: já encerrada, com ao menos 3 dias planejados e 80% dos minutos concluídos. */
public final class SemanasCumpridas {

    private static final int MINIMO_DIAS = 3;
    private static final int PERCENTUAL_MINIMO = 80;

    private SemanasCumpridas() {
    }

    /** Segundas-feiras das semanas cumpridas, da mais antiga à mais recente. */
    public static List<LocalDate> calcular(List<Dia> dias, LocalDate hoje) {
        LocalDate semanaAtual = PeriodoBRT.segundaDaSemana(hoje);
        return dias.stream()
                .filter(dia -> dia.planejados() > 0 && dia.data().isBefore(semanaAtual))
                .collect(Collectors.groupingBy(dia -> PeriodoBRT.segundaDaSemana(dia.data()),
                        TreeMap::new, Collectors.toList()))
                .entrySet().stream()
                .filter(semana -> cumprida(semana.getValue()))
                .map(semana -> semana.getKey())
                .toList();
    }

    private static boolean cumprida(List<Dia> dias) {
        long planejados = dias.stream().mapToLong(Dia::planejados).sum();
        long concluidos = dias.stream().mapToLong(Dia::concluidos).sum();
        return dias.size() >= MINIMO_DIAS && concluidos * 100 >= planejados * PERCENTUAL_MINIMO;
    }

    /** Minutos do plano aprovado vigente de um dia. */
    public record Dia(LocalDate data, long planejados, long concluidos) {
    }
}
