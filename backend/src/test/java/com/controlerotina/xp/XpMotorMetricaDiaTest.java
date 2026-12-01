package com.controlerotina.xp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class XpMotorMetricaDiaTest {

    @Test
    void deveRetornarXpProporcionalAteAMeta() {
        assertThat(XpMotor.xpMetricaDia(10, 20)).isEqualTo(5);
        assertThat(XpMotor.xpMetricaDia(20, 20)).isEqualTo(10);
    }

    @Test
    void deveRetornarZeroQuandoValorZero() {
        assertThat(XpMotor.xpMetricaDia(0, 20)).isZero();
    }

    @Test
    void deveGarantirMinimoDeUmXpComValorPositivoEMetaGrande() {
        assertThat(XpMotor.xpMetricaDia(1, 100)).isEqualTo(1);
        assertThat(XpMotor.xpMetricaDia(1, 100_000)).isEqualTo(1);
    }

    @Test
    void deveLimitarNoTetoQuandoValorUltrapassaAMeta() {
        assertThat(XpMotor.xpMetricaDia(21, 20)).isEqualTo(10);
        assertThat(XpMotor.xpMetricaDia(25, 20)).isEqualTo(10);
        assertThat(XpMotor.xpMetricaDia(10_000_000, 1)).isEqualTo(10);
    }

    @Test
    void deveArredondarMeiaUnidadeParaCima() {
        // 10 * 5 / 20 = 2,5 -> 3 ; 10 * 1 / 20 = 0,5 -> 1
        assertThat(XpMotor.xpMetricaDia(5, 20)).isEqualTo(3);
        assertThat(XpMotor.xpMetricaDia(1, 20)).isEqualTo(1);
    }

    @Test
    void deveTratarMetaUmComoXpCheioComUmaUnidade() {
        assertThat(XpMotor.xpMetricaDia(1, 1)).isEqualTo(10);
    }

    @Test
    void deveTratarMetaMaximaSemEstouro() {
        assertThat(XpMotor.xpMetricaDia(100_000, 100_000)).isEqualTo(10);
        assertThat(XpMotor.xpMetricaDia(50_000, 100_000)).isEqualTo(5);
    }

    @Test
    void deveRetornarZeroParaEntradasInvalidas() {
        assertThat(XpMotor.xpMetricaDia(-3, 20)).isZero();
        assertThat(XpMotor.xpMetricaDia(5, 0)).isZero();
    }

    @Test
    void deveSerMonotonicoNoValor() {
        int anterior = 0;
        for (int valor = 0; valor <= 30; valor++) {
            int xp = XpMotor.xpMetricaDia(valor, 20);
            assertThat(xp).isGreaterThanOrEqualTo(anterior);
            anterior = xp;
        }
    }
}
