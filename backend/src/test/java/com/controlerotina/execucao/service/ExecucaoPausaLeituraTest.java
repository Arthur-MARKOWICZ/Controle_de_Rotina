package com.controlerotina.execucao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.execucao.entity.ExecucaoPausa;
import com.controlerotina.execucao.repository.CumprimentoHabitoLinha;
import com.controlerotina.execucao.repository.ExecucaoPausaRepository;

@ExtendWith(MockitoExtension.class)
class ExecucaoPausaLeituraTest {

    private static final Instant INICIO = Instant.parse("2026-12-24T12:00:00Z");

    @Mock
    ExecucaoPausaRepository pausaRepository;

    @InjectMocks
    ExecucaoPausaLeitura leitura;

    @Test
    void deveAplicarSegundosDePausaNasLinhas() {
        UUID execucaoId = UUID.randomUUID();
        CumprimentoHabitoLinha linha = new CumprimentoHabitoLinha(
                UUID.randomUUID(), LocalDate.of(2026, 12, 24), 30, INICIO, INICIO.plusSeconds(1800), null,
                execucaoId, 0);
        when(pausaRepository.findByExecucaoIdIn(any())).thenReturn(List.of(
                new ExecucaoPausa(UUID.randomUUID(), execucaoId, UUID.randomUUID(),
                        INICIO.plusSeconds(60), INICIO.plusSeconds(180), INICIO, INICIO)));

        List<CumprimentoHabitoLinha> resultado = leitura.aplicar(List.of(linha));

        assertThat(resultado.get(0).segundosPausa()).isEqualTo(120);
        assertThat(resultado.get(0).minutosDedicados()).isEqualTo(28);
    }

    @Test
    void deveDevolverListaVaziaSemConsultar() {
        assertThat(leitura.aplicar(List.of())).isEmpty();
        verify(pausaRepository, never()).findByExecucaoIdIn(any());
    }

    @Test
    void deveIgnorarLinhaSemExecucaoId() {
        CumprimentoHabitoLinha linha = new CumprimentoHabitoLinha(
                UUID.randomUUID(), LocalDate.of(2026, 12, 24), 30, INICIO, INICIO.plusSeconds(600), null);

        assertThat(leitura.aplicar(List.of(linha))).containsExactly(linha);
        verify(pausaRepository, never()).findByExecucaoIdIn(any());
    }

    @Test
    void deveRetornarZeroQuandoNaoHaPausa() {
        UUID execucaoId = UUID.randomUUID();
        when(pausaRepository.findByExecucaoIdIn(any())).thenReturn(List.of());

        assertThat(leitura.segundosPorExecucao(List.of(execucaoId))).isEmpty();
    }

    @Test
    void segundosPorExecucaoNuloOuVazioNaoConsulta() {
        assertThat(leitura.segundosPorExecucao(null)).isEmpty();
        assertThat(leitura.segundosPorExecucao(List.of())).isEmpty();
        verify(pausaRepository, never()).findByExecucaoIdIn(any());
    }

    @Test
    void deveSomarVariasPausasDaMesmaExecucao() {
        UUID execucaoId = UUID.randomUUID();
        UUID usuario = UUID.randomUUID();
        when(pausaRepository.findByExecucaoIdIn(any())).thenReturn(List.of(
                new ExecucaoPausa(UUID.randomUUID(), execucaoId, usuario,
                        INICIO, INICIO.plusSeconds(30), INICIO, INICIO),
                new ExecucaoPausa(UUID.randomUUID(), execucaoId, usuario,
                        INICIO.plusSeconds(90), INICIO.plusSeconds(120), INICIO, INICIO)));

        assertThat(leitura.segundosPorExecucao(List.of(execucaoId)).get(execucaoId)).isEqualTo(60);
    }

    @Test
    void minutosDedicadosNaoFicamNegativosComPausaMaiorQueOIntervalo() {
        CumprimentoHabitoLinha linha = new CumprimentoHabitoLinha(
                UUID.randomUUID(), LocalDate.of(2026, 12, 24), 30, INICIO, INICIO.plusSeconds(60), null)
                .comSegundosPausa(120);

        assertThat(linha.minutosDedicados()).isZero();
    }
}
