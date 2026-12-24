package com.controlerotina.xp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;

class XpMotorPausaTest {

    private static final Instant INICIO = Instant.parse("2026-10-27T12:00:00Z");

    @Test
    void deveDescontarPausaDosMinutosEfetivos() {
        Instant fim = INICIO.plus(30, ChronoUnit.MINUTES);

        assertThat(XpMotor.minutosEfetivos(60, INICIO, fim, 10 * 60)).isEqualTo(20);
    }

    @Test
    void deveIgnorarPausaZeroComoCalculoAtual() {
        Instant fim = INICIO.plus(30, ChronoUnit.MINUTES);

        assertThat(XpMotor.minutosEfetivos(60, INICIO, fim, 0))
                .isEqualTo(XpMotor.minutosEfetivos(60, INICIO, fim));
    }

    @Test
    void deveRetornarZeroQuandoPausaCobreTodoOIntervalo() {
        Instant fim = INICIO.plus(10, ChronoUnit.MINUTES);

        assertThat(XpMotor.minutosEfetivos(60, INICIO, fim, 10 * 60)).isZero();
    }

    @Test
    void deveRetornarZeroQuandoPausaMaiorQueOIntervalo() {
        Instant fim = INICIO.plus(5, ChronoUnit.MINUTES);

        assertThat(XpMotor.minutosEfetivos(60, INICIO, fim, 20 * 60)).isZero();
    }

    @Test
    void deveTratarPausaNegativaComoZero() {
        Instant fim = INICIO.plus(30, ChronoUnit.MINUTES);

        assertThat(XpMotor.minutosEfetivos(60, INICIO, fim, -30)).isEqualTo(30);
    }

    @Test
    void deveManterCreditoCheioQuandoFocoAtingeOitentaPorCentoAposPausa() {
        Instant fim = INICIO.plus(70, ChronoUnit.MINUTES);

        assertThat(XpMotor.minutosEfetivos(60, INICIO, fim, 22 * 60)).isEqualTo(60);
    }

    @Test
    void naoDeveCreditarQuandoInicioOuFimNulosMesmoComPausa() {
        assertThat(XpMotor.minutosEfetivos(60, null, INICIO, 0)).isZero();
        assertThat(XpMotor.minutosEfetivos(60, INICIO, null, 10)).isZero();
    }
}
