package com.controlerotina.habito;

import com.controlerotina.habito.entity.EstadoMetricaDia;

/** Regras puras do dia de um hábito de métrica (estado derivado do valor e da meta do dia). */
public final class HabitoMetricaDiaCalculo {

    private HabitoMetricaDiaCalculo() {
    }

    public static EstadoMetricaDia estado(int valor, int metaDia) {
        if (valor <= 0) {
            return EstadoMetricaDia.VAZIO;
        }
        return valor >= metaDia ? EstadoMetricaDia.COMPLETO : EstadoMetricaDia.PARCIAL;
    }

    public static boolean superou(int valor, int metaDia) {
        return valor > metaDia;
    }
}
