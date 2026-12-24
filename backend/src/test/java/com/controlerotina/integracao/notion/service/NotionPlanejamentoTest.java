package com.controlerotina.integracao.notion.service;

import static com.controlerotina.integracao.notion.service.NotionPlanejamento.AvisoNotion.PRAZO_PASSADO;
import static com.controlerotina.integracao.notion.service.NotionPlanejamento.AvisoNotion.SEM_ESTIMATIVA;
import static com.controlerotina.integracao.notion.service.NotionPlanejamento.AvisoNotion.TITULO_CORTADO;
import static com.controlerotina.integracao.notion.service.NotionPlanejamento.MotivoIgnorada.CONCLUIDA;
import static com.controlerotina.integracao.notion.service.NotionPlanejamento.MotivoIgnorada.JA_IMPORTADA;
import static com.controlerotina.integracao.notion.service.NotionPlanejamento.MotivoIgnorada.SEM_TITULO;
import static com.controlerotina.integracao.notion.service.NotionPlanejamento.Unidade.HORAS;
import static com.controlerotina.integracao.notion.service.NotionPlanejamento.Unidade.MINUTOS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.controlerotina.integracao.notion.client.NotionClient.Linha;

class NotionPlanejamentoTest {

    /** 23/12/2026 12:00 BRT. */
    private static final String AGORA = "2026-12-23T15:00:00Z";

    private static NotionPlanejamento.Plano planejar(String agora, NotionPlanejamento.Unidade unidade,
            Set<String> jaImportadas, List<Linha> linhas) {
        return NotionPlanejamento.planejar(linhas, jaImportadas, unidade,
                Clock.fixed(Instant.parse(agora), ZoneOffset.UTC));
    }

    private static NotionPlanejamento.LinhaPlanejada unica(Linha linha, NotionPlanejamento.Unidade unidade) {
        return planejar(AGORA, unidade, Set.of(), List.of(linha)).novas().getFirst();
    }

    private static Linha linha(String titulo, String prazo, String estimativa) {
        return new Linha("p1", titulo, prazo, estimativa == null ? null : new BigDecimal(estimativa), false);
    }

    @Test
    void linhaCompletaNaoDeveTerAvisos() {
        var planejada = unica(linha("  Relatório  ", "2027-01-12", "90"), MINUTOS);

        assertThat(planejada.pageId()).isEqualTo("p1");
        assertThat(planejada.titulo()).isEqualTo("Relatório");
        assertThat(planejada.prazo()).isEqualTo(Instant.parse("2027-01-13T02:59:00Z")); // 12/01 23:59 BRT
        assertThat(planejada.duracaoMinutos()).isEqualTo(90);
        assertThat(planejada.avisos()).isEmpty();
    }

    @Test
    void horasDevemVirarMinutos() {
        var planejada = unica(linha("A", null, "1.5"), HORAS);

        assertThat(planejada.duracaoMinutos()).isEqualTo(90);
        assertThat(planejada.avisos()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "MINUTOS,20,30,ESTIMATIVA_ARREDONDADA", "MINUTOS,1,15,ESTIMATIVA_ARREDONDADA",
            "MINUTOS,20.5,30,ESTIMATIVA_ARREDONDADA", "MINUTOS,5999,6000,ESTIMATIVA_ARREDONDADA",
            "HORAS,0.1,15,ESTIMATIVA_ARREDONDADA", "MINUTOS,0,30,ESTIMATIVA_INVALIDA",
            "MINUTOS,-15,30,ESTIMATIVA_INVALIDA", "MINUTOS,6001,30,ESTIMATIVA_INVALIDA",
            "HORAS,101,30,ESTIMATIVA_INVALIDA", "MINUTOS,1e30,30,ESTIMATIVA_INVALIDA"})
    void estimativaForaDoPadraoDeveSerAjustadaComAviso(NotionPlanejamento.Unidade unidade, String valor,
            int minutos, NotionPlanejamento.AvisoNotion aviso) {
        var planejada = unica(linha("A", null, valor), unidade);

        assertThat(planejada.duracaoMinutos()).isEqualTo(minutos);
        assertThat(planejada.avisos()).containsExactly(aviso);
    }

    @ParameterizedTest
    @CsvSource({"MINUTOS,15,15", "MINUTOS,6000,6000", "HORAS,100,6000"})
    void limitesValidosNaoDevemGerarAviso(NotionPlanejamento.Unidade unidade, String valor, int minutos) {
        var planejada = unica(linha("A", null, valor), unidade);

        assertThat(planejada.duracaoMinutos()).isEqualTo(minutos);
        assertThat(planejada.avisos()).isEmpty();
    }

    @Test
    void semEstimativaDeveUsar30ComAviso() {
        var planejada = unica(linha("A", null, null), MINUTOS);

        assertThat(planejada.duracaoMinutos()).isEqualTo(30);
        assertThat(planejada.prazo()).isNull();
        assertThat(planejada.avisos()).containsExactly(SEM_ESTIMATIVA);
    }

    @ParameterizedTest
    @CsvSource({
            "2027-01-10T10:00:00.000-03:00,2027-01-10T13:00:00Z",
            "2027-01-10T10:00:00+09:00,2027-01-10T01:00:00Z",
            "2027-01-10T10:00:00Z,2027-01-10T10:00:00Z",
            "2026-12-31,2027-01-01T02:59:00Z"})
    void prazoDeveRespeitarOFusoOuAssumirFimDoDiaEmBrt(String prazo, String esperado) {
        assertThat(unica(linha("A", prazo, "30"), MINUTOS).prazo()).isEqualTo(Instant.parse(esperado));
    }

    @ParameterizedTest
    @CsvSource({
            // 23:58 BRT do dia do prazo: ainda vale
            "2026-12-24T02:58:00Z,2026-12-23,false",
            // exatamente 23:59 BRT: não passou
            "2026-12-24T02:59:00Z,2026-12-23,false",
            // meia-noite BRT: passou
            "2026-12-24T03:00:00Z,2026-12-23,true",
            // 22:00 BRT do dia 23 (já 24 em UTC): o prazo do dia 23 ainda vale
            "2026-12-24T01:00:00Z,2026-12-23,false"})
    void prazoPassadoDeveSerDescartadoComAviso(String agora, String prazo, boolean passado) {
        var planejada = planejar(agora, MINUTOS, Set.of(), List.of(linha("A", prazo, "30"))).novas().getFirst();

        assertThat(planejada.prazo() == null).isEqualTo(passado);
        assertThat(planejada.avisos()).isEqualTo(passado ? List.of(PRAZO_PASSADO) : List.of());
    }

    @ParameterizedTest
    @CsvSource({"120,120,false", "121,120,true", "130,120,true"})
    void tituloLongoDeveSerCortadoEm120(int tamanho, int esperado, boolean aviso) {
        var planejada = unica(linha("a".repeat(tamanho), null, "30"), MINUTOS);

        assertThat(planejada.titulo()).hasSize(esperado);
        assertThat(planejada.avisos().contains(TITULO_CORTADO)).isEqualTo(aviso);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void semTituloDeveSerIgnoradaSemDerrubarAsDemais(String titulo) {
        var plano = planejar(AGORA, MINUTOS, Set.of(),
                List.of(new Linha("p1", titulo == null ? "" : titulo, null, null, false),
                        new Linha("p2", "B", null, null, false)));

        assertThat(plano.ignoradas()).extracting(NotionPlanejamento.LinhaIgnorada::motivo).containsExactly(SEM_TITULO);
        assertThat(plano.novas()).extracting(NotionPlanejamento.LinhaPlanejada::pageId).containsExactly("p2");
    }

    @Test
    void concluidasEJaImportadasDevemFicarDeForaComOMotivo() {
        var plano = planejar(AGORA, MINUTOS, Set.of("p2"), List.of(
                new Linha("p1", "Feita", null, null, true),
                new Linha("p2", "Antiga", null, null, false),
                new Linha("p3", "Nova", null, null, false)));

        assertThat(plano.ignoradas())
                .extracting(NotionPlanejamento.LinhaIgnorada::titulo, NotionPlanejamento.LinhaIgnorada::motivo)
                .containsExactly(tuple("Feita", CONCLUIDA), tuple("Antiga", JA_IMPORTADA));
        assertThat(plano.novas()).extracting(NotionPlanejamento.LinhaPlanejada::pageId).containsExactly("p3");
        assertThat(plano.restantes()).isZero();
    }

    @Test
    void paginaRepetidaNaLeituraDeveEntrarUmaVez() {
        var plano = planejar(AGORA, MINUTOS, Set.of(),
                List.of(linha("A", null, "30"), linha("A", null, "30")));

        assertThat(plano.novas()).hasSize(1);
    }

    @Test
    void baseVaziaDeveDarPlanoZerado() {
        var plano = planejar(AGORA, MINUTOS, Set.of(), List.of());

        assertThat(plano.novas()).isEmpty();
        assertThat(plano.ignoradas()).isEmpty();
        assertThat(plano.restantes()).isZero();
    }

    @ParameterizedTest
    @CsvSource({"500,500,0", "501,500,1", "620,500,120"})
    void deveLimitarA500NovasEContarORestante(int total, int novas, int restantes) {
        List<Linha> linhas = IntStream.range(0, total)
                .mapToObj(i -> new Linha("p" + i, "T" + i, null, null, false)).toList();

        var plano = planejar(AGORA, MINUTOS, Set.of(), linhas);

        assertThat(plano.novas()).hasSize(novas);
        assertThat(plano.restantes()).isEqualTo(restantes);
    }

    @Test
    void jaImportadasNaoDevemContarNoLimite() {
        List<Linha> linhas = IntStream.range(0, 501)
                .mapToObj(i -> new Linha("p" + i, "T" + i, null, null, false)).toList();

        var plano = planejar(AGORA, MINUTOS, Set.of("p0"), linhas);

        assertThat(plano.novas()).hasSize(500);
        assertThat(plano.restantes()).isZero();
    }
}
