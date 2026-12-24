package com.controlerotina.execucao.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.controlerotina.execucao.dto.EstadoPausa;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.ExecucaoPausa;
import com.controlerotina.execucao.entity.StatusExecucao;

class ExecucaoPausaCalculoTest {

    private static final Instant INICIO = Instant.parse("2026-12-24T12:00:00Z");
    private static final UUID EXECUCAO = UUID.randomUUID();
    private static final UUID USUARIO = UUID.randomUUID();

    @Test
    void deveSomarApenasPausasEncerradasDaTentativaAtual() {
        ExecucaoPausa antiga = pausa(INICIO.minusSeconds(600), INICIO.minusSeconds(300));
        ExecucaoPausa atual = pausa(INICIO.plusSeconds(60), INICIO.plusSeconds(180));

        assertThat(ExecucaoPausaCalculo.segundosEncerrados(List.of(antiga, atual), INICIO)).isEqualTo(120);
    }

    @Test
    void deveIgnorarPausaAbertaNoAcumuladoEncerrado() {
        ExecucaoPausa aberta = pausa(INICIO.plusSeconds(30), null);

        assertThat(ExecucaoPausaCalculo.segundosEncerrados(List.of(aberta), INICIO)).isZero();
    }

    @Test
    void deveExporPausaAtivaNoEstado() {
        Execucao execucao = execucao();
        ExecucaoPausa aberta = pausa(INICIO.plusSeconds(90), null);

        EstadoPausa estado = ExecucaoPausaCalculo.estado(execucao, List.of(aberta));

        assertThat(estado.pausaAtiva()).isTrue();
        assertThat(estado.pausaIniciadaEm()).isEqualTo(INICIO.plusSeconds(90));
        assertThat(estado.segundosPausaAcumulados()).isZero();
    }

    @Test
    void deveRetornarEstadoVazioSemPausas() {
        EstadoPausa estado = ExecucaoPausaCalculo.estado(execucao(), List.of());

        assertThat(estado).isEqualTo(EstadoPausa.nenhuma());
    }

    @Test
    void naoDeveContarPausaAnteriorAoReinicio() {
        ExecucaoPausa antiga = pausa(INICIO.minusSeconds(120), INICIO.minusSeconds(60));

        assertThat(ExecucaoPausaCalculo.daTentativaAtual(antiga, INICIO)).isFalse();
        assertThat(ExecucaoPausaCalculo.segundosTotais(List.of(antiga), INICIO, INICIO.plusSeconds(300))).isZero();
    }

    @Test
    void deveZerarIntervaloNegativo() {
        ExecucaoPausa invertida = pausa(INICIO.plusSeconds(50), INICIO.plusSeconds(10));

        assertThat(ExecucaoPausaCalculo.segundosNoIntervalo(invertida, INICIO.plusSeconds(80))).isZero();
    }

    @Test
    void deveSomarPausaAbertaAteAgoraNoTotal() {
        ExecucaoPausa aberta = pausa(INICIO.plusSeconds(10), null);

        assertThat(ExecucaoPausaCalculo.segundosTotais(List.of(aberta), INICIO, INICIO.plusSeconds(40))).isEqualTo(30);
    }

    private static Execucao execucao() {
        return new Execucao(EXECUCAO, USUARIO, UUID.randomUUID(), StatusExecucao.EM_ANDAMENTO,
                INICIO, null, null, INICIO, INICIO);
    }

    private static ExecucaoPausa pausa(Instant inicio, Instant fim) {
        return new ExecucaoPausa(UUID.randomUUID(), EXECUCAO, USUARIO, inicio, fim, inicio, inicio);
    }
}
