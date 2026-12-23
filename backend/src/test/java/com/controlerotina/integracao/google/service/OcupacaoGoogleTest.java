package com.controlerotina.integracao.google.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.controlerotina.integracao.google.client.CompromissoGoogle;

class OcupacaoGoogleTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 10);
    private static final LocalTime DAS_18 = LocalTime.of(18, 0);
    private static final LocalTime AS_23 = LocalTime.of(23, 0);

    /** Horário de Brasília (-03:00, sem horário de verão). */
    private static CompromissoGoogle evento(String inicio, String fim) {
        return new CompromissoGoogle(instante(inicio), instante(fim));
    }

    private static Instant instante(String local) {
        return OffsetDateTime.parse(local + ":00-03:00").toInstant();
    }

    private static Map<LocalDate, Integer> calcular(CompromissoGoogle... eventos) {
        return OcupacaoGoogle.minutosPorDia(Arrays.asList(eventos), DAS_18, AS_23, DIA, DIA.plusDays(30));
    }

    @Test
    void reuniaoDentroDaJanelaContaInteira() {
        assertThat(calcular(evento("2026-12-10T19:00", "2026-12-10T20:00")).get(DIA)).isEqualTo(60);
    }

    @Test
    void sobreposicaoContaUmaVez() {
        assertThat(calcular(
                evento("2026-12-10T20:00", "2026-12-10T21:00"),
                evento("2026-12-10T19:00", "2026-12-10T20:30")).get(DIA)).isEqualTo(120);
    }

    @Test
    void eventoContidoEmOutroEAdjacentesNaoSomamEmDobro() {
        assertThat(calcular(
                evento("2026-12-10T18:00", "2026-12-10T21:00"),
                evento("2026-12-10T19:00", "2026-12-10T20:00"),
                evento("2026-12-10T21:00", "2026-12-10T22:00")).get(DIA)).isEqualTo(240);
    }

    @Test
    void parteForaDaJanelaEhRecortada() {
        assertThat(calcular(evento("2026-12-10T17:00", "2026-12-10T19:00")).get(DIA)).isEqualTo(60);
        assertThat(calcular(evento("2026-12-10T22:30", "2026-12-11T00:30")).get(DIA)).isEqualTo(30);
    }

    @Test
    void foraDaJanelaOuEncostandoNelaNaoConta() {
        Map<LocalDate, Integer> minutos = calcular(
                evento("2026-12-10T10:00", "2026-12-10T11:00"),
                evento("2026-12-10T17:00", "2026-12-10T18:00"),
                evento("2026-12-10T23:00", "2026-12-10T23:30"));

        assertThat(minutos.getOrDefault(DIA, 0)).isZero();
    }

    @Test
    void semEventosNenhumDiaTemOcupacao() {
        assertThat(OcupacaoGoogle.minutosPorDia(List.of(), DAS_18, AS_23, DIA, DIA.plusDays(30)).values())
                .allMatch(minutos -> minutos == 0);
    }

    @Test
    void eventoQueAtravessaAMeiaNoiteContaNosDoisDias() {
        Map<LocalDate, Integer> minutos = OcupacaoGoogle.minutosPorDia(
                List.of(evento("2026-12-10T23:00", "2026-12-11T19:00")),
                DAS_18, LocalTime.of(23, 59), DIA, DIA.plusDays(30));

        assertThat(minutos.get(DIA)).isEqualTo(59);
        assertThat(minutos.get(DIA.plusDays(1))).isEqualTo(60);
    }

    @Test
    void viradaDeAnoSeparaOsDiasNoFusoDeBrasilia() {
        // 31/12 22:00 BRT já é 01/01 em UTC: o dia precisa ser o de Brasília.
        LocalDate ultimo = LocalDate.of(2026, 12, 31);
        Map<LocalDate, Integer> minutos = OcupacaoGoogle.minutosPorDia(
                List.of(evento("2026-12-31T22:00", "2027-01-01T19:00")),
                DAS_18, AS_23, ultimo, ultimo.plusDays(30));

        assertThat(minutos.get(ultimo)).isEqualTo(60);
        assertThat(minutos.get(ultimo.plusDays(1))).isEqualTo(60);
    }

    @Test
    void diasForaDoPeriodoNaoAparecem() {
        Map<LocalDate, Integer> minutos = OcupacaoGoogle.minutosPorDia(
                List.of(evento("2026-11-30T19:00", "2026-12-02T20:00")),
                DAS_18, AS_23, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1));

        assertThat(minutos).containsOnlyKeys(LocalDate.of(2026, 12, 1));
        assertThat(minutos.get(LocalDate.of(2026, 12, 1))).isEqualTo(300);
    }
}
