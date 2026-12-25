package com.controlerotina.planner.motor;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;

class MotorMotivoTest {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final LocalDate DIA_D = LocalDate.of(2026, 10, 20); // terça
    private static final Instant CRIADA = Instant.parse("2026-10-01T10:00:00Z");

    @Test
    void deveRegistrarPrioridadeGeralComOsDadosDaDecisao() {
        Tarefa tarefa = tarefa(Prioridade.ALTA, StatusTarefa.PENDENTE, prazo(DIA_D.plusDays(2)), 120);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(tarefa), 120, DIA_D);

        assertThat(resultado.blocos().getFirst().motivo()).isEqualTo(new MotivoBloco(
                MotivoBloco.Origem.PRIORIDADE, Prioridade.ALTA, DIA_D.plusDays(2), false, 120));
    }

    @Test
    void deveRegistrarSaldoAntesDeCadaBloco() {
        Tarefa tarefa = tarefa(Prioridade.MEDIA, StatusTarefa.PENDENTE, prazo(DIA_D), 150);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(tarefa), 240, DIA_D);

        assertThat(resultado.blocos()).extracting(b -> b.motivo().saldoMinutos()).containsExactly(150, 60);
    }

    @Test
    void deveMarcarAtrasadaEAceitarTarefaSemPrazo() {
        Tarefa atrasada = tarefa(Prioridade.ALTA, StatusTarefa.ATRASADA, prazo(DIA_D.minusDays(1)), 30);
        Tarefa semPrazo = tarefa(Prioridade.BAIXA, StatusTarefa.PENDENTE, null, 30);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(atrasada, semPrazo), 60, DIA_D);

        assertThat(resultado.blocos().get(0).motivo().atrasada()).isTrue();
        assertThat(resultado.blocos().get(1).motivo().prazo()).isNull();
        assertThat(resultado.blocos().get(1).motivo().atrasada()).isFalse();
    }

    @Test
    void deveUsarODiaCivilBrtDoPrazo() {
        // 23:30 BRT de 20/10 já é 21/10 em UTC.
        Tarefa tarefa = tarefa(Prioridade.MEDIA, StatusTarefa.PENDENTE, Instant.parse("2026-10-21T02:30:00Z"), 30);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(tarefa), 60, DIA_D);

        assertThat(resultado.blocos().getFirst().motivo().prazo()).isEqualTo(DIA_D);
    }

    @Test
    void deveRegistrarReservaSoNaFatiaReservada() {
        UUID projeto = UUID.randomUUID();
        Tarefa tarefa = tarefa(Prioridade.BAIXA, StatusTarefa.PENDENTE, null, 120);
        tarefa.definirProjetoId(projeto, CRIADA);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(
                List.of(tarefa), 120, DIA_D, List.of(new MotorAlocacao.ReservaPedido(projeto, 60)));

        assertThat(resultado.blocos()).extracting(b -> b.motivo().origem())
                .containsExactly(MotivoBloco.Origem.RESERVA_PROJETO, MotivoBloco.Origem.PRIORIDADE);
        assertThat(resultado.blocos().getFirst().motivo().prioridade()).isEqualTo(Prioridade.BAIXA);
    }

    @Test
    void deveRegistrarHabitoSemDadosDeTarefa() {
        Habito habito = new Habito(UUID.randomUUID(), UUID.randomUUID(), "Ler", null, 30,
                Set.of(DiaSemana.TERCA), null, StatusHabito.ATIVO, 0, 0, CRIADA, CRIADA);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(), 60, DIA_D, List.of(), List.of(habito));

        assertThat(resultado.blocos().getFirst().motivo())
                .isEqualTo(new MotivoBloco(MotivoBloco.Origem.HABITO, null, null, null, null));
    }

    @Test
    void deveManterOMotivoNoBlocoTruncado() {
        Tarefa tarefa = tarefa(Prioridade.ALTA, StatusTarefa.PENDENTE, prazo(DIA_D), 180);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(tarefa), 90, DIA_D);

        assertThat(resultado.blocos().getFirst().truncado()).isTrue();
        assertThat(resultado.blocos().getFirst().motivo().saldoMinutos()).isEqualTo(180);
    }

    @Test
    void deveInformarMinutosForaEPrazoQuandoOPrazoEstoura() {
        Tarefa tarefa = tarefa(Prioridade.ALTA, StatusTarefa.PENDENTE, prazo(DIA_D), 105);

        ResultadoAlocacao resultado = MotorAlocacao.alocarJanela(
                        List.of(tarefa), Map.of(tarefa.getId(), 105),
                        List.of(new MotorAlocacao.DiaCapacidade(DIA_D, 60)))
                .get(DIA_D);

        assertThat(resultado.itensNaoAlocados()).singleElement().satisfies(item -> {
            assertThat(item.minutosFora()).isEqualTo(45);
            assertThat(item.prazo()).isEqualTo(DIA_D);
        });
    }

    @Test
    void deveInformarSaldoTodoSemCapacidadeESemPrazo() {
        Tarefa tarefa = tarefa(Prioridade.ALTA, StatusTarefa.PENDENTE, null, 90);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(tarefa), 0, DIA_D);

        assertThat(resultado.blocos()).isEmpty();
        assertThat(resultado.itensNaoAlocados()).singleElement().satisfies(item -> {
            assertThat(item.minutosFora()).isEqualTo(90);
            assertThat(item.prazo()).isNull();
        });
    }

    @Test
    void naoDeveInformarMinutosForaNemPrazoParaHabito() {
        Habito habito = new Habito(UUID.randomUUID(), UUID.randomUUID(), "Ler", null, 30,
                Set.of(DiaSemana.TERCA), null, StatusHabito.ATIVO, 0, 0, CRIADA, CRIADA);

        ResultadoAlocacao resultado = MotorAlocacao.alocar(List.of(), 0, DIA_D, List.of(), List.of(habito));

        assertThat(resultado.itensNaoAlocados()).singleElement().satisfies(item -> {
            assertThat(item.minutosFora()).isNull();
            assertThat(item.prazo()).isNull();
        });
    }

    private static Instant prazo(LocalDate dia) {
        return dia.atTime(18, 0).atZone(ZONE).toInstant();
    }

    private static Tarefa tarefa(Prioridade prioridade, StatusTarefa status, Instant prazo, int minutos) {
        return new Tarefa(UUID.randomUUID(), UUID.randomUUID(), "T", "d", prioridade, prazo, status,
                minutos, CRIADA, CRIADA);
    }
}
