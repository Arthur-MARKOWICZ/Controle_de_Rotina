package com.controlerotina.integracao.google.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.controlerotina.integracao.google.entity.GoogleCalendarEvento;
import com.controlerotina.integracao.google.service.DiferencaGoogle.Desejado;
import com.controlerotina.integracao.google.service.DiferencaGoogle.Existente;
import com.controlerotina.integracao.google.service.DiferencaGoogle.Resultado;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;

class DiferencaGoogleTest {

    private static final Instant AGORA = Instant.parse("2026-12-01T12:00:00Z");
    private static final UUID USUARIO = UUID.randomUUID();

    private static Tarefa tarefa(UUID usuario, String titulo, Instant prazo, StatusTarefa status) {
        return new Tarefa(UUID.randomUUID(), usuario, titulo, "", Prioridade.MEDIA, prazo, status, 30, AGORA, AGORA);
    }

    private static List<Desejado> desejados(Tarefa... tarefas) {
        return DiferencaGoogle.desejados(USUARIO, List.of(tarefas));
    }

    @Test
    void tarefaNovaDeveVirarCriar() {
        Tarefa t = tarefa(USUARIO, "Pagar", Instant.parse("2026-12-10T15:00:00Z"), StatusTarefa.PENDENTE);

        Resultado r = DiferencaGoogle.calcular(desejados(t), List.of());

        assertThat(r.criar()).containsExactly(new Desejado(t.getId(), LocalDate.of(2026, 12, 10), "Pagar"));
        assertThat(r.atualizar()).isEmpty();
        assertThat(r.apagar()).isEmpty();
    }

    @Test
    void vinculoIgualAoDesejadoNaoDeveGerarNada() {
        Tarefa t = tarefa(USUARIO, "Pagar", Instant.parse("2026-12-10T15:00:00Z"), StatusTarefa.EM_PROGRESSO);
        GoogleCalendarEvento vinculo = new GoogleCalendarEvento(t.getId(), UUID.randomUUID(),
                LocalDate.of(2026, 12, 10), "Pagar", AGORA);

        assertThat(DiferencaGoogle.calcular(desejados(t), List.of(Existente.de(vinculo))).vazio()).isTrue();
    }

    @Test
    void prazoDas2330BrtDeveFicarNoDiaCerto() {
        // 23:30 BRT de 31/12 = 02:30Z de 01/01; o dia civil é o de São Paulo.
        Tarefa t = tarefa(USUARIO, "Virada", Instant.parse("2027-01-01T02:30:00Z"), StatusTarefa.PENDENTE);

        assertThat(desejados(t).getFirst().dia()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void primeiroMinutoDoAnoBrtDeveIrParaOutroAno() {
        Tarefa t = tarefa(USUARIO, "Ano novo", Instant.parse("2027-01-01T03:00:00Z"), StatusTarefa.PENDENTE);

        assertThat(desejados(t).getFirst().dia()).isEqualTo(LocalDate.of(2027, 1, 1));
    }

    @Test
    void tarefaSemPrazoEExcluidaNaoDevemEntrar() {
        Tarefa semPrazo = tarefa(USUARIO, "Sem prazo", null, StatusTarefa.PENDENTE);
        Tarefa excluida = tarefa(USUARIO, "Excluída", Instant.parse("2026-12-10T15:00:00Z"), StatusTarefa.PENDENTE);
        excluida.softDelete(AGORA);

        assertThat(desejados(semPrazo, excluida)).isEmpty();
    }

    @Test
    void atrasadaDeveEntrarMantendoADataDoPrazo() {
        Tarefa t = tarefa(USUARIO, "Velha", Instant.parse("2026-11-01T15:00:00Z"), StatusTarefa.ATRASADA);

        assertThat(desejados(t)).containsExactly(new Desejado(t.getId(), LocalDate.of(2026, 11, 1), "Velha"));
    }

    @Test
    void tituloIgualComDataDiferenteDeveVirarAtualizar() {
        Tarefa t = tarefa(USUARIO, "Pagar", Instant.parse("2026-12-11T15:00:00Z"), StatusTarefa.PENDENTE);
        Existente antigo = new Existente(t.getId(), LocalDate.of(2026, 12, 10), "Pagar");

        Resultado r = DiferencaGoogle.calcular(desejados(t), List.of(antigo));

        assertThat(r.atualizar()).containsExactly(new Desejado(t.getId(), LocalDate.of(2026, 12, 11), "Pagar"));
        assertThat(r.criar()).isEmpty();
        assertThat(r.apagar()).isEmpty();
    }

    @Test
    void eventoForaDoGoogleDeveVirarAtualizar() {
        Tarefa t = tarefa(USUARIO, "Pagar", Instant.parse("2026-12-10T15:00:00Z"), StatusTarefa.PENDENTE);

        Resultado r = DiferencaGoogle.calcular(desejados(t), List.of(new Existente(t.getId(), null, null)));

        assertThat(r.atualizar()).hasSize(1);
    }

    @Test
    void tarefaFinalizadaCanceladaOuSemPrazoDeveVirarApagar() {
        Tarefa finalizada = tarefa(USUARIO, "A", Instant.parse("2026-12-10T15:00:00Z"), StatusTarefa.FINALIZADA);
        Tarefa cancelada = tarefa(USUARIO, "B", Instant.parse("2026-12-10T15:00:00Z"), StatusTarefa.CANCELADA);
        Tarefa semPrazo = tarefa(USUARIO, "C", null, StatusTarefa.PENDENTE);
        List<Existente> existentes = List.of(finalizada, cancelada, semPrazo).stream()
                .map(t -> new Existente(t.getId(), LocalDate.of(2026, 12, 10), t.getTitulo())).toList();

        Resultado r = DiferencaGoogle.calcular(desejados(finalizada, cancelada, semPrazo), existentes);

        assertThat(r.apagar()).containsExactlyInAnyOrder(finalizada.getId(), cancelada.getId(), semPrazo.getId());
        assertThat(r.criar()).isEmpty();
    }

    @Test
    void tarefaDeOutroUsuarioNuncaDeveEntrar() {
        Tarefa alheia = tarefa(UUID.randomUUID(), "Alheia", Instant.parse("2026-12-10T15:00:00Z"), StatusTarefa.PENDENTE);

        assertThat(desejados(alheia)).isEmpty();
        assertThat(DiferencaGoogle.calcular(desejados(alheia), List.of()).vazio()).isTrue();
    }

    @Test
    void listasVaziasNaoDevemGerarNada() {
        assertThat(DiferencaGoogle.calcular(List.of(), List.of()).vazio()).isTrue();
    }
}
