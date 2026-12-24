package com.controlerotina.planner.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Contagem de falhas engolidas do job diário (rotina.job.falhas). */
class PropostaGeracaoServiceTest {

    private static final UUID USUARIO = UUID.randomUUID();
    private static final LocalDate DIA = LocalDate.of(2026, 10, 20);

    private final PlanoRepository planoRepository = mock(PlanoRepository.class);
    private final PlannerGeracaoService geracao = mock(PlannerGeracaoService.class);
    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final PropostaGeracaoService service = new PropostaGeracaoService(planoRepository,
            mock(BlocoPlanoRepository.class), mock(ExecucaoRepository.class), geracao,
            Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC), meterRegistry);

    @Test
    void naoDeveContarFalhaQuandoAPropostaEGerada() {
        service.tentarGerarPropostaIsolado(USUARIO, DIA);

        assertThat(falhas()).isZero();
    }

    @Test
    void deveEngolirEContarUmaFalhaQuandoAGeracaoIsoladaFalha() {
        doThrow(new IllegalStateException("x")).when(geracao).gerarProposta(USUARIO, DIA);

        assertThatCode(() -> service.tentarGerarPropostaIsolado(USUARIO, DIA)).doesNotThrowAnyException();

        assertThat(falhas()).isEqualTo(1);
    }

    @Test
    void naoDeveContarFalhaQueSobeParaQuemChamou() {
        doThrow(new IllegalStateException("x")).when(geracao).gerarProposta(USUARIO, DIA);

        assertThatThrownBy(() -> service.tentarGerarProposta(USUARIO, DIA))
                .isInstanceOf(IllegalStateException.class);

        assertThat(falhas()).isZero();
    }

    @Test
    void naoDeveContarNemGerarQuandoNaoHaPlanoAprovadoNoDiaAnterior() {
        when(planoRepository.findFirstByUsuarioIdAndDataAndStatusOrderByVersaoDesc(
                USUARIO, DIA.minusDays(1), StatusPlano.APROVADO)).thenReturn(Optional.empty());

        assertThat(service.gerarSeDiaAnteriorIncompleto(USUARIO, DIA)).isFalse();

        assertThat(falhas()).isZero();
        verifyNoInteractions(geracao);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            // plano aprovado em 25/10: só gera se algum prazo do lote chegar lá (nulo = janela inteira)
            "2026-10-21T12:00:00Z|2026-10-26T12:00:00Z|1",
            "2026-10-21T12:00:00Z|2026-10-24T12:00:00Z|0",
            "2026-10-21T12:00:00Z|-|1",
            "2026-10-01T12:00:00Z|2026-10-02T12:00:00Z|0"})
    void loteDeveGerarNoMaximoUmaProposta(Instant a, Instant b, int geracoes) {
        when(planoRepository.existsByUsuarioIdAndDataAndStatus(USUARIO, DIA.plusDays(5), StatusPlano.APROVADO))
                .thenReturn(true);

        service.gerarSeAlgumaNaJanelaAprovada(USUARIO, Arrays.asList(a, b));

        verify(geracao, times(geracoes)).gerarProposta(USUARIO, DIA);
    }

    @Test
    void loteVazioNaoDeveConsultarPlanos() {
        service.gerarSeAlgumaNaJanelaAprovada(USUARIO, List.of());

        verifyNoInteractions(planoRepository, geracao);
    }

    private double falhas() {
        return meterRegistry.get("rotina.job.falhas").tag("job", "planner-geracao-diaria").counter().count();
    }
}
