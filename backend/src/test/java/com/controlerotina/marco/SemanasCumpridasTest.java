package com.controlerotina.marco;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.marco.SemanasCumpridas.Dia;

/** Regra pura: 80% dos minutos, mínimo de 3 dias com plano e só semanas encerradas. */
class SemanasCumpridasTest {

    private static final LocalDate SEGUNDA = LocalDate.of(2026, 12, 21);
    private static final LocalDate TERCA_SEGUINTE = LocalDate.of(2026, 12, 29);

    @Test
    void deveCumprirComExatamente80PorCento() {
        assertThat(calcular(semana(SEGUNDA, 240))).containsExactly(SEGUNDA);
    }

    @Test
    void naoDeveCumprirCom239De300Minutos() {
        assertThat(calcular(semana(SEGUNDA, 239))).isEmpty();
    }

    @Test
    void naoDeveCumprirComSoDoisDiasMesmoTudoConcluido() {
        assertThat(calcular(List.of(new Dia(SEGUNDA, 100, 100), new Dia(SEGUNDA.plusDays(1), 100, 100)))).isEmpty();
    }

    @Test
    void deveSomarOsMinutosDaSemanaENaoExigir80PorCentoEmCadaDia() {
        // 100 + 200 + 0 de 100 + 200 + 50 = 300 de 350 (85,7%)
        assertThat(calcular(List.of(
                new Dia(SEGUNDA, 100, 100),
                new Dia(SEGUNDA.plusDays(3), 200, 200),
                new Dia(SEGUNDA.plusDays(6), 50, 0)))).containsExactly(SEGUNDA);
    }

    @Test
    void semDiasNaoDeveHaverSemanaCumprida() {
        assertThat(calcular(List.of())).isEmpty();
    }

    @Test
    void naoDeveCumprirSemanaSemNenhumMinutoPlanejado() {
        assertThat(calcular(List.of(
                new Dia(SEGUNDA, 0, 0), new Dia(SEGUNDA.plusDays(1), 0, 0), new Dia(SEGUNDA.plusDays(2), 0, 0))))
                .isEmpty();
    }

    @Test
    void naoDeveContarSemanaCorrenteMesmoComTudoConcluido() {
        assertThat(SemanasCumpridas.calcular(semana(SEGUNDA, 300), LocalDate.of(2026, 12, 24))).isEmpty();
    }

    @Test
    void semanaSoDeveContarDepoisDaMeiaNoiteDeDomingoEmBrt() {
        LocalDate domingo2330 = diaBrt("2026-12-28T02:30:00Z");
        LocalDate segunda0000 = diaBrt("2026-12-28T03:00:00Z");

        assertThat(SemanasCumpridas.calcular(semana(SEGUNDA, 300), domingo2330)).isEmpty();
        assertThat(SemanasCumpridas.calcular(semana(SEGUNDA, 300), segunda0000)).containsExactly(SEGUNDA);
    }

    @Test
    void deveJuntarNaMesmaSemanaOsDiasDosDoisLadosDaViradaDeAno() {
        LocalDate segundaDaVirada = LocalDate.of(2025, 12, 29);

        assertThat(calcular(List.of(
                new Dia(LocalDate.of(2025, 12, 31), 100, 100),
                new Dia(LocalDate.of(2026, 1, 1), 100, 100),
                new Dia(LocalDate.of(2026, 1, 4), 100, 100)))).containsExactly(segundaDaVirada);
    }

    @Test
    void naoDeveJuntarDomingoComASegundaSeguinte() {
        assertThat(calcular(List.of(
                new Dia(SEGUNDA.minusDays(2), 100, 100),
                new Dia(SEGUNDA.minusDays(1), 100, 100),
                new Dia(SEGUNDA, 100, 100)))).isEmpty();
    }

    @Test
    void deveDevolverAsSemanasEmOrdemMesmoComDiasForaDeOrdem() {
        List<Dia> dias = new ArrayList<>(semana(SEGUNDA, 300));
        dias.addAll(semana(SEGUNDA.minusWeeks(3), 300));
        dias.addAll(semana(SEGUNDA.minusWeeks(1), 100));

        assertThat(calcular(dias)).containsExactly(SEGUNDA.minusWeeks(3), SEGUNDA);
    }

    private static List<LocalDate> calcular(List<Dia> dias) {
        return SemanasCumpridas.calcular(dias, TERCA_SEGUINTE);
    }

    /** 3 dias de 100 minutos; os concluídos são distribuídos a partir da segunda. */
    private static List<Dia> semana(LocalDate segunda, int concluidos) {
        List<Dia> dias = new ArrayList<>();
        int restante = concluidos;
        for (int i = 0; i < 3; i++) {
            int noDia = Math.min(100, restante);
            restante -= noDia;
            dias.add(new Dia(segunda.plusDays(i), 100, noDia));
        }
        return dias;
    }

    private static LocalDate diaBrt(String instante) {
        return Instant.parse(instante).atZone(PeriodoBRT.ZONE).toLocalDate();
    }
}
