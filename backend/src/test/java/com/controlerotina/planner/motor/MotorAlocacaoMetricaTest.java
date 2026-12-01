package com.controlerotina.planner.motor;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;

/** Hábito METRICA não tem duração: o planner nunca o aloca nem o conta na capacidade. */
class MotorAlocacaoMetricaTest {

    /** Terça-feira. */
    private static final LocalDate DIA_D = LocalDate.of(2026, 10, 20);
    private static final Instant CRIADO = Instant.parse("2026-10-01T10:00:00Z");
    private static final Set<DiaSemana> TERCA = EnumSet.of(DiaSemana.TERCA);

    private static Habito metrica() {
        return Habito.metrica(UUID.randomUUID(), UUID.randomUUID(), "Ler", null, "págs", 20, TERCA, null,
                CRIADO, CRIADO);
    }

    private static Habito tempo() {
        return new Habito(UUID.randomUUID(), UUID.randomUUID(), "Correr", null, 60, TERCA, null,
                StatusHabito.ATIVO, 0, 0, CRIADO, CRIADO);
    }

    @Test
    void deveAlocarSoOHabitoDeTempoQuandoHaUmDeCada() {
        Habito tempo = tempo();

        ResultadoAlocacao r = MotorAlocacao.alocar(List.of(), 120, DIA_D, List.of(), List.of(tempo, metrica()));

        assertThat(r.blocos()).hasSize(1);
        assertThat(r.blocos().get(0).duracaoMinutos()).isEqualTo(60);
        assertThat(r.blocos().get(0).habitoId()).isEqualTo(tempo.getId());
    }

    @Test
    void filtroDeElegiveisDeveExcluirMetrica() {
        Habito metrica = metrica();
        Habito tempo = tempo();

        List<Habito> elegiveis = MotorAlocacao.filtrarHabitosElegiveis(List.of(metrica, tempo), DIA_D);

        assertThat(elegiveis).containsExactly(tempo);
    }

    @Test
    void habitoSoDeMetricaNaoDeveGerarBlocoNemConflito() {
        ResultadoAlocacao r = MotorAlocacao.alocar(List.of(), 120, DIA_D, List.of(), List.of(metrica()));

        assertThat(r.blocos()).isEmpty();
        assertThat(r.itensNaoAlocados()).isEmpty();
        assertThat(r.temConflito()).isFalse();
    }

    @Test
    void metricaNaoDeveConsumirCapacidadeDoHabitoDeTempo() {
        // capacidade de 60 min só comporta o hábito de tempo de 60 min; a métrica não pode empurrá-lo para fora
        ResultadoAlocacao r = MotorAlocacao.alocar(List.of(), 60, DIA_D, List.of(), List.of(metrica(), tempo(), metrica()));

        assertThat(r.blocos()).hasSize(1);
        assertThat(r.itensNaoAlocados()).isEmpty();
    }

    @Test
    void metricaSemCapacidadeNaoDeveSerOmitida() {
        ResultadoAlocacao r = MotorAlocacao.alocar(List.of(), 0, DIA_D, List.of(), List.of(metrica()));

        assertThat(r.blocos()).isEmpty();
        assertThat(r.itensNaoAlocados()).isEmpty();
    }

    @Test
    void metricaPausadaOuForaDoDiaTambemNaoApareceNosElegiveis() {
        Habito pausada = metrica();
        pausada.pausar(CRIADO);

        assertThat(MotorAlocacao.filtrarHabitosElegiveis(List.of(pausada), DIA_D)).isEmpty();
    }

    @Test
    void habitoMetricaTemTipoEDuracaoNula() {
        Habito m = metrica();

        assertThat(m.isMetrica()).isTrue();
        assertThat(m.getDuracaoMinutos()).isNull();
        assertThat(m.getMetaDiaria()).isEqualTo(20);
        assertThat(m.getUnidade()).isEqualTo("págs");
    }
}
