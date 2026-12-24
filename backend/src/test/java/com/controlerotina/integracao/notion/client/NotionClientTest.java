package com.controlerotina.integracao.notion.client;

import static com.controlerotina.integracao.notion.NotionFalso.API;
import static com.controlerotina.integracao.notion.NotionFalso.TOKEN;
import static com.controlerotina.integracao.notion.NotionFalso.caixa;
import static com.controlerotina.integracao.notion.NotionFalso.data;
import static com.controlerotina.integracao.notion.NotionFalso.falha;
import static com.controlerotina.integracao.notion.NotionFalso.json;
import static com.controlerotina.integracao.notion.NotionFalso.limite;
import static com.controlerotina.integracao.notion.NotionFalso.linha;
import static com.controlerotina.integracao.notion.NotionFalso.numero;
import static com.controlerotina.integracao.notion.NotionFalso.pagina;
import static com.controlerotina.integracao.notion.NotionFalso.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

import com.controlerotina.integracao.notion.NotionFalso;
import com.controlerotina.integracao.notion.NotionProperties;
import com.controlerotina.shared.exception.NotionBaseNaoEncontradaException;
import com.controlerotina.shared.exception.NotionIndisponivelException;
import com.controlerotina.shared.exception.NotionOcupadoException;
import com.controlerotina.shared.exception.NotionSemPermissaoException;
import com.controlerotina.shared.exception.NotionTokenInvalidoException;

@ExtendWith(OutputCaptureExtension.class)
class NotionClientTest {

    private static final NotionClient.ColunasEscolhidas TODAS =
            new NotionClient.ColunasEscolhidas("title", "praz", "esti", "situ", Set.of("o-feito", "o-cancelado"));

    private final NotionFalso notion = new NotionFalso();
    private final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-23T15:00:00Z"));
    private final Clock relogio = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora.get();
        }
    };
    private final NotionClient client =
            new NotionClient(new NotionProperties(NotionFalso.CHAVE, API), notion.builder, relogio);

    @Test
    void listarBasesDeveFiltrarDataSourcesComTokenEVersaoFixa() {
        List<NotionClient.Base> bases = client.listarBases(TOKEN);

        assertThat(bases).containsExactly(new NotionClient.Base("11111111-1111-1111-1111-111111111111", "Faculdade"));
        var chamada = notion.chamadas.getFirst();
        assertThat(chamada.metodo()).isEqualTo("POST");
        assertThat(chamada.url()).isEqualTo(API + "/search");
        assertThat(chamada.autorizacao()).isEqualTo("Bearer " + TOKEN);
        assertThat(chamada.versao()).isEqualTo("2026-12-01");
        assertThat(chamada.corpo()).contains("\"data_source\"");
    }

    @Test
    void listarBasesVaziaDeveDevolverListaVazia() {
        notion.resposta = c -> json("{\"results\":[],\"has_more\":false,\"next_cursor\":null}");

        assertThat(client.listarBases(TOKEN)).isEmpty();
    }

    @Test
    void buscarColunasDeveTrazerTiposEOpcoesDoGrupoConcluido() {
        List<NotionClient.Coluna> colunas = client.buscarColunas(TOKEN, "11111111-1111-1111-1111-111111111111");

        assertThat(notion.chamadas.getFirst().url()).isEqualTo(API + "/data_sources/11111111-1111-1111-1111-111111111111");
        assertThat(colunas).extracting(NotionClient.Coluna::id)
                .containsExactlyInAnyOrder("title", "praz", "esti", "situ", "chk", "nota");
        assertThat(colunas).filteredOn(c -> c.id().equals("situ")).singleElement().satisfies(c -> {
            assertThat(c.nome()).isEqualTo("Situação");
            assertThat(c.tipo()).isEqualTo("status");
            assertThat(c.opcoesConcluidas()).containsExactlyInAnyOrder("o-feito", "o-cancelado");
        });
    }

    @Test
    void consultarDevePedirAsColunasELerOsValores() {
        notion.linhas.add(linha("p1", "Relatório", data("2027-01-10", "2027-01-12"), numero("1.5"), status("o-feito")));
        notion.linhas.add(linha("p2", "", data(null, null), numero("null"), status(null)));

        NotionClient.Leitura leitura = client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS);

        assertThat(notion.chamadas.getFirst().url()).startsWith(API + "/data_sources/11111111-1111-1111-1111-111111111111/query?")
                .contains("filter_properties=title", "filter_properties=praz", "filter_properties=esti",
                        "filter_properties=situ");
        assertThat(leitura.parcial()).isFalse();
        assertThat(leitura.linhas()).containsExactly(
                new NotionClient.Linha("p1", "Relatório", "2027-01-12", new BigDecimal("1.5"), true),
                new NotionClient.Linha("p2", "", null, null, false));
    }

    @Test
    void soOTituloEscolhidoDeveIgnorarAsDemaisColunas() {
        notion.linhas.add(linha("p1", "A", data("2027-01-12", null), numero("60"), caixa(true)));

        NotionClient.Leitura leitura = client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111",
                new NotionClient.ColunasEscolhidas("title", null, null, null, Set.of()));

        assertThat(leitura.linhas()).containsExactly(new NotionClient.Linha("p1", "A", null, null, false));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void caixaDeSelecaoDeveDefinirAConclusao(boolean marcada) {
        notion.linhas.add(linha("p1", "A", caixa(marcada)));

        NotionClient.Leitura leitura = client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111",
                new NotionClient.ColunasEscolhidas("title", null, null, "chk", Set.of()));

        assertThat(leitura.linhas()).singleElement().extracting(NotionClient.Linha::concluida).isEqualTo(marcada);
    }

    @Test
    void idDeColunaJaCodificadoNaoDeveSerCodificadoDeNovo() {
        client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111",
                new NotionClient.ColunasEscolhidas("title", "%3AabC", null, null, Set.of()));

        assertThat(notion.chamadas.getFirst().url()).contains("filter_properties=%3AabC").doesNotContain("%253A");
    }

    @ParameterizedTest
    @ValueSource(strings = {"x/../../users", "..", "base", "11111111-1111-1111-1111-11111111111", ""})
    void idDeBaseQueNaoEUuidDeveSerRecusadoSemChamarONotion(String id) {
        assertThatThrownBy(() -> client.buscarColunas(TOKEN, id))
                .isInstanceOf(NotionBaseNaoEncontradaException.class);
        assertThatThrownBy(() -> client.consultar(TOKEN, id, TODAS))
                .isInstanceOf(NotionBaseNaoEncontradaException.class);
        assertThat(notion.chamadas).isEmpty();
    }

    @Test
    void idDeBaseSemHifensDeveSerAceito() {
        client.buscarColunas(TOKEN, "1111111111111111111111111111111a");

        assertThat(notion.chamadas.getFirst().url()).endsWith("/data_sources/1111111111111111111111111111111a");
    }

    @Test
    void resultadoIncompletoComCursorDeveSeguirPaginandoESinalizarOCorte() {
        notion.resposta = c -> c.corpo().contains("start_cursor")
                ? pagina(List.of(linha("p2", "B")), null)
                : json("""
                        {"results":[%s],"has_more":true,"next_cursor":"100",
                         "request_status":{"type":"incomplete","incomplete_reason":"query_result_limit_reached"}}
                        """.formatted(linha("p1", "A")));

        NotionClient.Leitura leitura = client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS);

        assertThat(leitura.linhas()).extracting(NotionClient.Linha::pageId).containsExactly("p1", "p2");
        assertThat(leitura.parcial()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"40,false", "41,true"})
    void leituraQuePassaDoPrazoTotalDeveLancarIndisponivel(int segundosPorPagina, boolean estoura) {
        notion.resposta = c -> {
            agora.updateAndGet(i -> i.plusSeconds(segundosPorPagina));
            return c.corpo().contains("start_cursor")
                    ? pagina(List.of(linha("p2", "B")), null)
                    : pagina(List.of(linha("p1", "A")), "100");
        };

        if (estoura) {
            assertThatThrownBy(() -> client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS))
                    .isInstanceOf(NotionIndisponivelException.class);
            assertThat(notion.chamadas).hasSize(1);
        } else {
            assertThat(client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS).linhas()).hasSize(2);
        }
    }

    @ParameterizedTest
    @CsvSource({"40,2", "41,1"})
    void esquemaEConsultaDevemDividirOMesmoPrazo(int segundosNoEsquema, int chamadas) {
        notion.resposta = c -> {
            if (!c.ehConsulta()) {
                agora.updateAndGet(i -> i.plusSeconds(segundosNoEsquema));
            }
            return notion.padrao(c);
        };

        if (chamadas == 1) {
            assertThatThrownBy(() -> client.ler(TOKEN, "11111111-1111-1111-1111-111111111111", colunas -> TODAS))
                    .isInstanceOf(NotionIndisponivelException.class);
        } else {
            assertThat(client.ler(TOKEN, "11111111-1111-1111-1111-111111111111", colunas -> TODAS).linhas()).isEmpty();
        }
        assertThat(notion.chamadas).hasSize(chamadas);
    }

    @Test
    void esperaDe429QueNaoCabeNoPrazoDeveFalharSemDormirNemRepetir() {
        notion.resposta = c -> {
            agora.updateAndGet(i -> i.plusSeconds(38));
            return limite("3");
        };

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionOcupadoException.class);
        assertThat(notion.chamadas).hasSize(1);
    }

    @Test
    void listagemDeBasesQuePassaDoPrazoNaoDevePedirOutraPagina() {
        notion.resposta = c -> {
            agora.updateAndGet(i -> i.plusSeconds(41));
            return json("{\"results\":[],\"has_more\":true,\"next_cursor\":\"1\"}");
        };

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionIndisponivelException.class);
        assertThat(notion.chamadas).hasSize(1);
    }

    @Test
    void erroDeConexaoDeveLogarACausaRaizSemOToken(CapturedOutput saida) {
        notion.resposta = c -> withException(new SocketTimeoutException("Read timed out"));

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionIndisponivelException.class);
        assertThat(saida.getAll()).contains("SocketTimeoutException: Read timed out").doesNotContain(TOKEN);
    }

    @Test
    void deveSeguirOCursorAteOFim() {
        for (int i = 0; i < 250; i++) {
            notion.linhas.add(linha("p" + i, "T" + i));
        }

        NotionClient.Leitura leitura = client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS);

        assertThat(leitura.linhas()).hasSize(250);
        assertThat(leitura.parcial()).isFalse();
        assertThat(notion.chamadas).hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(ints = {2000, 2001})
    void deveLerNoMaximo2000LinhasEAvisarQuandoHaMais(int total) {
        for (int i = 0; i < total; i++) {
            notion.linhas.add(linha("p" + i, "T"));
        }

        NotionClient.Leitura leitura = client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS);

        assertThat(leitura.linhas()).hasSize(2000);
        assertThat(leitura.parcial()).isEqualTo(total > 2000);
        assertThat(notion.chamadas).hasSize(20);
    }

    @Test
    void leituraCortadaPeloNotionDeveSerParcial() {
        notion.resposta = c -> json("""
                {"results":[],"has_more":false,"next_cursor":null,
                 "request_status":{"type":"incomplete","incomplete_reason":"query_result_limit_reached"}}
                """);

        assertThat(client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS).parcial()).isTrue();
    }

    @Test
    void limiteComEsperaCurtaDeveRepetir() {
        AtomicInteger n = new AtomicInteger();
        notion.resposta = c -> n.incrementAndGet() <= 2 ? limite("0") : notion.padrao(c);

        assertThat(client.listarBases(TOKEN)).hasSize(1);
        assertThat(notion.chamadas).hasSize(3);
    }

    @Test
    void limitePersistenteDeveDesistirDepoisDeDuasRepeticoes() {
        notion.resposta = c -> limite("0");

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionOcupadoException.class);
        assertThat(notion.chamadas).hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"6", "120"})
    void esperaMaiorQue5SegundosDeveFalharSemRepetir(String segundos) {
        notion.resposta = c -> limite(segundos);

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionOcupadoException.class);
        assertThat(notion.chamadas).hasSize(1);
    }

    @Test
    void status401DeveLancarTokenInvalido() {
        notion.resposta = c -> falha(HttpStatus.UNAUTHORIZED);

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionTokenInvalidoException.class);
    }

    @Test
    void status403DeveLancarSemPermissao() {
        notion.resposta = c -> falha(HttpStatus.FORBIDDEN);

        assertThatThrownBy(() -> client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS))
                .isInstanceOf(NotionSemPermissaoException.class);
    }

    @Test
    void status404DeveLancarBaseNaoEncontrada() {
        notion.resposta = c -> falha(HttpStatus.NOT_FOUND);

        assertThatThrownBy(() -> client.buscarColunas(TOKEN, "22222222-2222-2222-2222-222222222222"))
                .isInstanceOf(NotionBaseNaoEncontradaException.class);
    }

    @Test
    void status500DeveLancarIndisponivelSemTokenNoLog(CapturedOutput saida) {
        notion.resposta = c -> falha(HttpStatus.INTERNAL_SERVER_ERROR);

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionIndisponivelException.class);
        assertThat(saida.getAll()).doesNotContain(TOKEN);
    }

    @Test
    void timeoutNaSegundaPaginaDeveLancarIndisponivel() {
        notion.resposta = c -> c.corpo().contains("start_cursor")
                ? withException(new SocketTimeoutException())
                : pagina(List.of(linha("p1", "A")), "100");

        assertThatThrownBy(() -> client.consultar(TOKEN, "11111111-1111-1111-1111-111111111111", TODAS))
                .isInstanceOf(NotionIndisponivelException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{isto nao e json", "", "<!doctype html>"})
    void respostaMalformadaDeveLancarIndisponivel(String corpo) {
        notion.resposta = c -> json(corpo);

        assertThatThrownBy(() -> client.listarBases(TOKEN)).isInstanceOf(NotionIndisponivelException.class);
    }
}
