package com.controlerotina.habito.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.execucao.repository.CumprimentoHabitoLinha;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.habito.dto.ClassificacaoHabito;
import com.controlerotina.habito.dto.HabitoPanoramaResponse;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.HabitoMetricaDia;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;
import com.controlerotina.habito.repository.HabitoRepository;

@ExtendWith(MockitoExtension.class)
class HabitoPanoramaServiceTest {

    private static final UUID USUARIO = UUID.randomUUID();
    // 00:30 BRT de 15/11/2026 (domingo); em UTC ainda seria 15/11 03:30.
    private static final Instant AGORA = Instant.parse("2026-11-15T03:30:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 11, 15);
    private static final Set<DiaSemana> TODOS = EnumSet.allOf(DiaSemana.class);

    @Mock
    HabitoRepository habitoRepository;
    @Mock
    ExecucaoRepository execucaoRepository;
    @Mock
    HabitoMetricaDiaRepository metricaDiaRepository;

    HabitoPanoramaService service;

    @BeforeEach
    void setUp() {
        com.controlerotina.execucao.service.ExecucaoPausaLeitura pausaLeitura =
                org.mockito.Mockito.mock(com.controlerotina.execucao.service.ExecucaoPausaLeitura.class);
        org.mockito.Mockito.lenient().when(pausaLeitura.aplicar(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> inv.getArgument(0));
        service = new HabitoPanoramaService(habitoRepository, execucaoRepository, metricaDiaRepository,
                pausaLeitura, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveRetornar100QuandoCumpriuTodosOsDiasPrevistos() {
        Habito h = habito(TODOS, HOJE.minusDays(40));

        HabitoPanoramaResponse r = service.calcular(h, dias(HOJE, 0, 14), HOJE);

        assertThat(r.aderencia14d()).isEqualTo(100);
        assertThat(r.classificacao()).isEqualTo(ClassificacaoHabito.EM_DIA);
        assertThat(r.diasSemCumprimento()).isZero();
    }

    @Test
    void deveIgnorarDiasAnterioresACriacaoEJanelaAnteriorNulaParaHabitoNovo() {
        Habito h = habito(TODOS, HOJE.minusDays(3));

        HabitoPanoramaResponse r = service.calcular(h, Set.of(HOJE.minusDays(3), HOJE.minusDays(2)), HOJE);

        assertThat(r.aderencia14d()).isEqualTo(66);
        assertThat(r.aderenciaAnterior14d()).isNull();
        assertThat(r.classificacao()).isEqualTo(ClassificacaoHabito.EM_DIA);
    }

    @Test
    void deveClassificarComoEmDiaHabitoCriadoHaDoisDiasSemCumprimento() {
        HabitoPanoramaResponse r = service.calcular(habito(TODOS, HOJE.minusDays(2)), Set.of(), HOJE);

        assertThat(r.classificacao()).isEqualTo(ClassificacaoHabito.EM_DIA);
    }

    @Test
    void deveClassificarComoParadoComNoveDiasSemCumprir() {
        Habito h = habito(TODOS, HOJE.minusDays(30));

        HabitoPanoramaResponse r = service.calcular(h, dias(HOJE.minusDays(9), 0, 10), HOJE);

        assertThat(r.diasSemCumprimento()).isEqualTo(9);
        assertThat(r.classificacao()).isEqualTo(ClassificacaoHabito.PARADO);
    }

    @Test
    void deveComecarParadoExatamenteNoSetimoDiaESerAtencaoNoSexto() {
        assertThat(HabitoPanoramaService.classificar(7, 30, 40, null)).isEqualTo(ClassificacaoHabito.PARADO);
        assertThat(HabitoPanoramaService.classificar(6, 30, 40, null)).isEqualTo(ClassificacaoHabito.ATENCAO);
        // criado há menos de 7 dias nunca fica parado
        assertThat(HabitoPanoramaService.classificar(6, 6, null, null)).isEqualTo(ClassificacaoHabito.EM_DIA);
    }

    @Test
    void deveClassificarAtencaoPorQuedaDe15PontosEEmDiaCom14() {
        assertThat(HabitoPanoramaService.classificar(0, 60, 60, 78)).isEqualTo(ClassificacaoHabito.ATENCAO);
        assertThat(HabitoPanoramaService.classificar(0, 60, 63, 78)).isEqualTo(ClassificacaoHabito.ATENCAO);
        assertThat(HabitoPanoramaService.classificar(0, 60, 64, 78)).isEqualTo(ClassificacaoHabito.EM_DIA);
        assertThat(HabitoPanoramaService.classificar(0, 60, 50, 64)).isEqualTo(ClassificacaoHabito.EM_DIA);
    }

    @Test
    void deveClassificarAtencaoQuandoAderenciaAbaixoDe50() {
        assertThat(HabitoPanoramaService.classificar(0, 60, 49, null)).isEqualTo(ClassificacaoHabito.ATENCAO);
        assertThat(HabitoPanoramaService.classificar(0, 60, 50, null)).isEqualTo(ClassificacaoHabito.EM_DIA);
    }

    @Test
    void naoDevePenalizarHojePrevistoAindaNaoCumprido() {
        Habito h = habito(TODOS, HOJE.minusDays(40));

        HabitoPanoramaResponse r = service.calcular(h, dias(HOJE.minusDays(1), 0, 13), HOJE);

        assertThat(r.aderencia14d()).isEqualTo(100);
    }

    @Test
    void deveContarHojeComoPrevistoQuandoJaCumprido() {
        Habito h = habito(TODOS, HOJE.minusDays(40));
        // 12 dos 13 dias anteriores + hoje: 13 de 14 previstos
        Set<LocalDate> cumpridos = dias(HOJE.minusDays(1), 0, 12);
        cumpridos.add(HOJE);

        assertThat(service.calcular(h, cumpridos, HOJE).aderencia14d()).isEqualTo(92);
    }

    @Test
    void deveContarApenasDiasPrevistosDaSemana() {
        // seg a sex; hoje domingo: janela hoje-13..hoje tem 10 dias úteis
        Habito h = habito(EnumSet.range(DiaSemana.SEGUNDA, DiaSemana.SEXTA), HOJE.minusDays(40));
        Set<LocalDate> cumpridos = new HashSet<>();
        for (int i = 0; i < 14; i++) {
            LocalDate d = HOJE.minusDays(i);
            if (d.getDayOfWeek().getValue() <= 5) {
                cumpridos.add(d);
            }
        }

        assertThat(service.calcular(h, cumpridos, HOJE).aderencia14d()).isEqualTo(100);
    }

    @Test
    void deveRetornarListaVaziaSemConsultarCumprimentos() {
        when(habitoRepository.findByUsuarioIdAndStatusAndDeletedAtIsNull(USUARIO, StatusHabito.ATIVO))
                .thenReturn(List.of());

        assertThat(service.listar(USUARIO)).isEmpty();
        verifyNoInteractions(execucaoRepository, metricaDiaRepository);
    }

    @Test
    void deveOrdenarPorRiscoEDepoisPorMenorAderencia() {
        Habito emDia = habito(TODOS, HOJE.minusDays(40));
        Habito parado = habito(TODOS, HOJE.minusDays(40));
        Habito atencao = habito(TODOS, HOJE.minusDays(40));
        when(habitoRepository.findByUsuarioIdAndStatusAndDeletedAtIsNull(USUARIO, StatusHabito.ATIVO))
                .thenReturn(List.of(emDia, parado, atencao));
        List<CumprimentoHabitoLinha> linhas = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            linhas.add(linha(emDia.getId(), HOJE.minusDays(i)));
        }
        for (int i = 0; i < 14; i += 2) { // 50% mas sem cumprir hoje... ainda assim EM_DIA/ATENCAO conforme regra
            linhas.add(linha(atencao.getId(), HOJE.minusDays(i)));
        }
        linhas.add(linha(parado.getId(), HOJE.minusDays(12)));
        when(execucaoRepository.listarCumprimentosHabitosNoIntervalo(any(), anyCollection(), any(), any(), any()))
                .thenReturn(linhas);

        List<HabitoPanoramaResponse> r = service.listar(USUARIO);

        assertThat(r).extracting(HabitoPanoramaResponse::id)
                .containsExactly(parado.getId(), atencao.getId(), emDia.getId());
    }

    @Test
    void deveCumprirHabitoPorQuantidadeSoQuandoValorBateAMeta() {
        Habito m = Habito.metrica(UUID.randomUUID(), USUARIO, "Água", null, "copos", 8, TODOS, null,
                HOJE.minusDays(40).atStartOfDay().toInstant(ZoneOffset.UTC), AGORA);
        when(habitoRepository.findByUsuarioIdAndStatusAndDeletedAtIsNull(USUARIO, StatusHabito.ATIVO))
                .thenReturn(List.of(m));
        when(metricaDiaRepository.findByHabitoIdInAndDataBetween(anyCollection(), any(), any()))
                .thenReturn(List.of(
                        metricaDia(m.getId(), HOJE.minusDays(1), 8, 8),
                        metricaDia(m.getId(), HOJE.minusDays(2), 5, 8),
                        metricaDia(m.getId(), HOJE.minusDays(3), 0, 8)));

        HabitoPanoramaResponse r = service.listar(USUARIO).get(0);

        assertThat(r.diasSemCumprimento()).isEqualTo(1);
        assertThat(r.aderencia14d()).isEqualTo(7); // 1 de 13 dias previstos (hoje pendente não conta)
        assertThat(r.classificacao()).isEqualTo(ClassificacaoHabito.ATENCAO);
    }

    private static Set<LocalDate> dias(LocalDate ultimo, int de, int ate) {
        Set<LocalDate> s = new HashSet<>();
        for (int i = de; i < ate; i++) {
            s.add(ultimo.minusDays(i));
        }
        return s;
    }

    private static Habito habito(Set<DiaSemana> dias, LocalDate criado) {
        Instant c = criado.atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(12 * 3600);
        return new Habito(UUID.randomUUID(), USUARIO, "H", null, 30, dias, LocalTime.of(7, 0),
                StatusHabito.ATIVO, 0, 0, c, c);
    }

    private static CumprimentoHabitoLinha linha(UUID habitoId, LocalDate data) {
        Instant t = Instant.parse("2026-11-01T10:00:00Z");
        return new CumprimentoHabitoLinha(habitoId, data, 30, t, t, 30);
    }

    private static HabitoMetricaDia metricaDia(UUID habitoId, LocalDate data, int valor, int meta) {
        HabitoMetricaDia d = new HabitoMetricaDia(UUID.randomUUID(), USUARIO, habitoId, data, meta, AGORA);
        d.atualizar(valor, 0, AGORA);
        return d;
    }
}
