package com.controlerotina.habito;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.controlerotina.habito.entity.EstadoMetricaDia;

class HabitoMetricaDiaCalculoTest {

    @Test
    void deveSerVazioComValorZero() {
        assertThat(HabitoMetricaDiaCalculo.estado(0, 20)).isEqualTo(EstadoMetricaDia.VAZIO);
        assertThat(HabitoMetricaDiaCalculo.superou(0, 20)).isFalse();
    }

    @Test
    void deveSerParcialNoLimiteInferior() {
        assertThat(HabitoMetricaDiaCalculo.estado(1, 20)).isEqualTo(EstadoMetricaDia.PARCIAL);
    }

    @Test
    void deveSerParcialUmAbaixoDaMeta() {
        assertThat(HabitoMetricaDiaCalculo.estado(19, 20)).isEqualTo(EstadoMetricaDia.PARCIAL);
        assertThat(HabitoMetricaDiaCalculo.superou(19, 20)).isFalse();
    }

    @Test
    void deveSerCompletoNaMetaSemSuperar() {
        assertThat(HabitoMetricaDiaCalculo.estado(20, 20)).isEqualTo(EstadoMetricaDia.COMPLETO);
        assertThat(HabitoMetricaDiaCalculo.superou(20, 20)).isFalse();
    }

    @Test
    void deveSerCompletoESuperouAcimaDaMeta() {
        assertThat(HabitoMetricaDiaCalculo.estado(21, 20)).isEqualTo(EstadoMetricaDia.COMPLETO);
        assertThat(HabitoMetricaDiaCalculo.superou(21, 20)).isTrue();
    }

    @Test
    void deveSerCompletoComMetaUmEValorUm() {
        assertThat(HabitoMetricaDiaCalculo.estado(1, 1)).isEqualTo(EstadoMetricaDia.COMPLETO);
    }

    @Test
    void deveTratarValorNegativoComoVazio() {
        assertThat(HabitoMetricaDiaCalculo.estado(-5, 20)).isEqualTo(EstadoMetricaDia.VAZIO);
    }

    @Test
    void deveSuportarMetaMaxima() {
        assertThat(HabitoMetricaDiaCalculo.estado(99_999, 100_000)).isEqualTo(EstadoMetricaDia.PARCIAL);
        assertThat(HabitoMetricaDiaCalculo.estado(100_000, 100_000)).isEqualTo(EstadoMetricaDia.COMPLETO);
    }
}
