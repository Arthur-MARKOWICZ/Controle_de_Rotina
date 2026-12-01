package com.controlerotina.habito.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;

@ExtendWith(MockitoExtension.class)
class HabitoStreakMetricaTest {

    private static final Instant AGORA = Instant.parse("2026-10-20T15:00:00Z");
    private static final LocalDate SEG = LocalDate.of(2026, 10, 19);
    private static final LocalDate TER = LocalDate.of(2026, 10, 20);
    private static final Set<DiaSemana> TODOS = Set.of(DiaSemana.values());

    @Mock
    ExecucaoRepository execucaoRepository;
    @Mock
    HabitoMetricaDiaRepository metricaDiaRepository;

    private HabitoStreakService service(Instant agora) {
        return new HabitoStreakService(execucaoRepository, metricaDiaRepository, Clock.fixed(agora, ZoneOffset.UTC));
    }

    private HabitoStreakService service;

    @BeforeEach
    void setUp() {
        service = service(AGORA);
    }

    private static Habito metrica(Set<DiaSemana> dias, int streak, int melhor) {
        Habito h = Habito.metrica(UUID.randomUUID(), UUID.randomUUID(), "Ler", null, "páginas", 20, dias, null,
                AGORA, AGORA);
        h.atualizarStreak(streak, melhor, AGORA);
        return h;
    }

    private void datasComProgresso(Habito h, LocalDate ate, LocalDate... datas) {
        when(metricaDiaRepository.listarDatasComProgressoAte(h.getId(), ate)).thenReturn(List.of(datas));
    }

    @Test
    void deveIniciarSequenciaEmUmComPrimeiroValor() {
        Habito h = metrica(TODOS, 0, 0);
        datasComProgresso(h, TER, TER);

        service.recalcularMetrica(h, TER);

        assertThat(h.getStreakAtual()).isEqualTo(1);
        assertThat(h.getMelhorStreak()).isEqualTo(1);
    }

    @Test
    void deveSubirDeTresParaQuatroComValorUmNoDiaSeguinte() {
        Habito h = metrica(TODOS, 3, 3);
        datasComProgresso(h, TER, TER, SEG, SEG.minusDays(1), SEG.minusDays(2));

        service.recalcularMetrica(h, TER);

        assertThat(h.getStreakAtual()).isEqualTo(4);
        assertThat(h.getMelhorStreak()).isEqualTo(4);
    }

    @Test
    void deveVoltarDeQuatroParaTresAoDesfazerOValorDoDiaAteZero() {
        Habito h = metrica(TODOS, 4, 4);
        datasComProgresso(h, TER, SEG, SEG.minusDays(1), SEG.minusDays(2));

        service.recalcularMetrica(h, TER);

        assertThat(h.getStreakAtual()).isEqualTo(3);
        assertThat(h.getMelhorStreak()).isEqualTo(4);
    }

    @Test
    void deveQuebrarQuandoDiaAgendadoAnteriorNaoTemProgresso() {
        Habito h = metrica(TODOS, 5, 5);
        datasComProgresso(h, TER, TER, SEG.minusDays(1));

        service.recalcularMetrica(h, TER);

        assertThat(h.getStreakAtual()).isEqualTo(1);
    }

    @Test
    void deveIgnorarDiasForaDeDiasSemana() {
        Habito h = metrica(Set.of(DiaSemana.SEGUNDA, DiaSemana.QUARTA, DiaSemana.SEXTA), 0, 0);
        LocalDate sexta = LocalDate.of(2026, 10, 23);
        datasComProgresso(h, sexta, sexta, LocalDate.of(2026, 10, 21), SEG);

        service.recalcularMetrica(h, sexta);

        assertThat(h.getStreakAtual()).isEqualTo(3);
    }

    @Test
    void deveAtravessarAViradaDeSemana() {
        Habito h = metrica(TODOS, 0, 0);
        LocalDate segundaSeguinte = LocalDate.of(2026, 10, 26);
        datasComProgresso(h, segundaSeguinte, segundaSeguinte, LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 24));

        service.recalcularMetrica(h, segundaSeguinte);

        assertThat(h.getStreakAtual()).isEqualTo(3);
    }

    @Test
    void naoDeveBaixarOMelhorStreakQuandoASequenciaCai() {
        Habito h = metrica(TODOS, 10, 10);
        datasComProgresso(h, TER, TER);

        service.recalcularMetrica(h, TER);

        assertThat(h.getStreakAtual()).isEqualTo(1);
        assertThat(h.getMelhorStreak()).isEqualTo(10);
    }

    @Test
    void deveZerarSequenciaAoDesfazerUnicoDiaSemHistorico() {
        Habito h = metrica(TODOS, 1, 1);
        datasComProgresso(h, TER);

        service.recalcularMetrica(h, TER);

        assertThat(h.getStreakAtual()).isZero();
        assertThat(h.getMelhorStreak()).isEqualTo(1);
    }

    @Test
    void quebraPreguicosaDeveZerarQuandoOntemENenhumDiaTemProgresso() {
        Habito h = metrica(TODOS, 3, 3);
        when(metricaDiaRepository.existsByHabitoIdAndDataAndValorGreaterThan(h.getId(), TER, 0)).thenReturn(false);
        when(metricaDiaRepository.existsByHabitoIdAndDataAndValorGreaterThan(h.getId(), SEG, 0)).thenReturn(false);

        boolean alterado = service.aplicarQuebraPreguicosa(h);

        assertThat(alterado).isTrue();
        assertThat(h.getStreakAtual()).isZero();
        verifyNoInteractions(execucaoRepository);
    }

    @Test
    void quebraPreguicosaNaoDeveAlterarQuandoOntemTeveProgresso() {
        Habito h = metrica(TODOS, 3, 3);
        when(metricaDiaRepository.existsByHabitoIdAndDataAndValorGreaterThan(h.getId(), TER, 0)).thenReturn(false);
        when(metricaDiaRepository.existsByHabitoIdAndDataAndValorGreaterThan(h.getId(), SEG, 0)).thenReturn(true);

        assertThat(service.aplicarQuebraPreguicosa(h)).isFalse();
        assertThat(h.getStreakAtual()).isEqualTo(3);
    }

    @Test
    void quebraPreguicosaEmLoteDeveUsarTabelaDeMetricaEDataBrtAMeiaNoite() {
        // 2026-10-21T02:30Z = 20/10 23:30 BRT: "hoje" ainda e terca
        HabitoStreakService svc = service(Instant.parse("2026-10-21T02:30:00Z"));
        Habito h = metrica(TODOS, 2, 2);
        when(metricaDiaRepository.listarCumprimentosNasDatas(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[] {h.getId(), TER}));

        List<Habito> alterados = svc.aplicarQuebraPreguicosaEmLote(List.of(h));

        assertThat(alterados).isEmpty();
        assertThat(h.getStreakAtual()).isEqualTo(2);
        verifyNoInteractions(execucaoRepository);
    }

    @Test
    void quebraPreguicosaEmLoteDeveZerarHabitoSemProgressoOntemNemHoje() {
        Habito h = metrica(TODOS, 2, 2);
        when(metricaDiaRepository.listarCumprimentosNasDatas(any(), any())).thenReturn(List.of());

        List<Habito> alterados = service.aplicarQuebraPreguicosaEmLote(List.of(h));

        assertThat(alterados).containsExactly(h);
        assertThat(h.getStreakAtual()).isZero();
        verifyNoInteractions(execucaoRepository);
    }

    @Test
    void quebraPreguicosaNaoDeveConsultarMetricaParaHabitoDeTempo() {
        Habito tempo = new Habito(UUID.randomUUID(), UUID.randomUUID(), "Correr", null, 30, TODOS, null,
                com.controlerotina.habito.entity.StatusHabito.ATIVO, 2, 2, AGORA, AGORA);
        when(execucaoRepository.listarCumprimentosHabitoNasDatas(any(), any(), eq(com.controlerotina.execucao.entity.StatusExecucao.CONCLUIDO)))
                .thenReturn(List.of());

        service.aplicarQuebraPreguicosaEmLote(List.of(tempo));

        verifyNoInteractions(metricaDiaRepository);
    }
}
