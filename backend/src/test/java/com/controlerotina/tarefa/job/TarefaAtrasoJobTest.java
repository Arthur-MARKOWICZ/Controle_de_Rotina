package com.controlerotina.tarefa.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import com.controlerotina.tarefa.service.TarefaService;

@ExtendWith(MockitoExtension.class)
class TarefaAtrasoJobTest {

    @Mock
    TarefaService tarefaService;

    final MeterRegistry meterRegistry = new SimpleMeterRegistry();

    TarefaAtrasoJob job;

    @BeforeEach
    void criarJob() {
        job = new TarefaAtrasoJob(tarefaService, meterRegistry);
    }

    @Test
    void deveDelegarProcessamentoAoServico() {
        job.processarAtrasos();

        verify(tarefaService).processarAtrasos();
        verifyNoMoreInteractions(tarefaService);
    }

    @Test
    void falhaNoServicoNaoPropaga() {
        doThrow(new RuntimeException("falha no batch")).when(tarefaService).processarAtrasos();

        assertThatCode(() -> job.processarAtrasos()).doesNotThrowAnyException();
        verify(tarefaService).processarAtrasos();
    }

    @Test
    void errorResponseExceptionNaoPropaga() {
        doThrow(new ErrorResponseException(HttpStatus.CONFLICT)).when(tarefaService).processarAtrasos();

        assertThatCode(() -> job.processarAtrasos()).doesNotThrowAnyException();
        verify(tarefaService).processarAtrasos();
    }

    @Test
    void npeNoServicoNaoPropaga() {
        doThrow(new NullPointerException("repo nulo")).when(tarefaService).processarAtrasos();

        assertThatCode(() -> job.processarAtrasos()).doesNotThrowAnyException();
        verify(tarefaService).processarAtrasos();
    }

    @Test
    void illegalStateNaoPropaga() {
        doThrow(new IllegalStateException("clock")).when(tarefaService).processarAtrasos();

        assertThatCode(() -> job.processarAtrasos()).doesNotThrowAnyException();
        verify(tarefaService).processarAtrasos();
    }

    @Test
    void umaChamadaNaoDisparaOServicoDuasVezes() {
        job.processarAtrasos();

        verify(tarefaService, times(1)).processarAtrasos();
    }

    @Test
    void recuperaAposFalhaNaChamadaAnterior() {
        doThrow(new RuntimeException("falha")).doNothing().when(tarefaService).processarAtrasos();

        assertThatCode(() -> job.processarAtrasos()).doesNotThrowAnyException();
        job.processarAtrasos();

        verify(tarefaService, times(2)).processarAtrasos();
    }
    @Test
    void deveExporContadorDeFalhasZeradoNaSubida() {
        assertThat(falhas()).isZero();
    }

    @Test
    void naoDeveContarFalhaEmExecucaoComSucesso() {
        job.processarAtrasos();

        assertThat(falhas()).isZero();
    }

    @Test
    void deveContarCadaExecucaoComErro() {
        doThrow(new IllegalStateException("x")).doThrow(new IllegalStateException("y")).doNothing()
                .when(tarefaService).processarAtrasos();

        job.processarAtrasos();
        assertThat(falhas()).isEqualTo(1);
        job.processarAtrasos();
        job.processarAtrasos();

        assertThat(falhas()).isEqualTo(2);
    }

    private double falhas() {
        return meterRegistry.get("rotina.job.falhas").tag("job", "tarefa-atraso").counter().count();
    }

}
