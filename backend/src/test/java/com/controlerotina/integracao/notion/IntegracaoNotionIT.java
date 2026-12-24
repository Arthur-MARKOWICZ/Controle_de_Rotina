package com.controlerotina.integracao.notion;

import static com.controlerotina.integracao.notion.NotionFalso.caixa;
import static com.controlerotina.integracao.notion.NotionFalso.data;
import static com.controlerotina.integracao.notion.NotionFalso.falha;
import static com.controlerotina.integracao.notion.NotionFalso.limite;
import static com.controlerotina.integracao.notion.NotionFalso.linha;
import static com.controlerotina.integracao.notion.NotionFalso.numero;
import static com.controlerotina.integracao.notion.NotionFalso.pagina;
import static com.controlerotina.integracao.notion.NotionFalso.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpStatus.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.google.service.GoogleCalendarSyncService;
import com.controlerotina.planner.service.PlannerGeracaoService;

/** Endpoints /integracoes/notion, importação e export, com o Notion simulado. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureTestRestTemplate
@Testcontainers
class IntegracaoNotionIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-12-23T15:00:00Z"); // 12:00 BRT
    private static final String BASE = "/integracoes/notion";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    static final NotionFalso NOTION = new NotionFalso();

    @DynamicPropertySource
    static void notion(DynamicPropertyRegistry registry) {
        registry.add("app.notion.token-encryption-key", () -> NotionFalso.CHAVE);
        registry.add("app.notion.api-url", () -> NotionFalso.API);
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        RestClient.Builder notionBuilder() {
            return NOTION.builder;
        }

        @Bean
        @Primary
        Clock relogio() {
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return Clock.fixed(AGORA, zone);
                }

                @Override
                public Instant instant() {
                    return AGORA;
                }
            };
        }
    }

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @MockitoSpyBean PlannerGeracaoService geracao;
    @MockitoSpyBean GoogleCalendarSyncService agenda;

    private String tokenA;
    private UUID usuarioA;
    private String tokenB;
    private UUID usuarioB;

    @BeforeEach
    void setUp() {
        NOTION.reset();
        tokenA = cadastrarELogar("n-a-" + UUID.randomUUID() + "@email.com");
        usuarioA = idDe(tokenA);
        tokenB = cadastrarELogar("n-b-" + UUID.randomUUID() + "@email.com");
        usuarioB = idDe(tokenB);
    }

    // ---------- conexão ----------

    @Test
    void statusSemConexaoDeveVirDisponivelEDesconectado() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, BASE, tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("disponivel", true).containsEntry("conectado", false)
                .containsEntry("conectadoEm", null);
    }

    @Test
    void deveConectarGravandoOTokenCifradoSemDevolveLo() {
        ResponseEntity<Map> response = chamar(HttpMethod.PUT, BASE, tokenA, Map.of("token", NotionFalso.TOKEN));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsOnlyKeys("disponivel", "conectado", "conectadoEm")
                .containsEntry("conectado", true).containsEntry("conectadoEm", "2026-12-23T15:00:00Z");
        assertThat(gravado(usuarioA)).doesNotContain(NotionFalso.TOKEN);
        assertThat(new TokenCifrador(NotionFalso.CHAVE).decifrar(gravado(usuarioA))).isEqualTo(NotionFalso.TOKEN);
    }

    @Test
    void conectarDeNovoDeveSubstituirOTokenSemSegundaLinha() {
        conectar(tokenA);

        assertThat(chamar(HttpMethod.PUT, BASE, tokenA, Map.of("token", "ntn_novo")).getStatusCode()).isEqualTo(OK);

        assertThat(conexoes(usuarioA)).isEqualTo(1);
        assertThat(new TokenCifrador(NotionFalso.CHAVE).decifrar(gravado(usuarioA))).isEqualTo("ntn_novo");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "401|422|Token do Notion inválido",
            "403|422|Integração do Notion sem permissão de leitura",
            "500|502|Notion indisponível"})
    void tokenRecusadoNaoDeveGravarNada(int doNotion, int daApi, String titulo) {
        NOTION.resposta = c -> falha(org.springframework.http.HttpStatus.valueOf(doNotion));

        ResponseEntity<Map> response = chamar(HttpMethod.PUT, BASE, tokenA, Map.of("token", "ntn_ruim"));

        assertThat(response.getStatusCode().value()).isEqualTo(daApi);
        assertThat(response.getBody()).containsEntry("title", titulo);
        assertThat(response.getBody().toString()).doesNotContain("ntn_ruim");
        assertThat(conexoes(usuarioA)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ntn_a\nb", "ntn_a\r\nX-Outro: 1", "ntn_ção", "ntn_a b"})
    void tokenQueNaoCabeEmCabecalhoDeveDar422SemChamarONotion(String valor) {
        ResponseEntity<Map> response = chamar(HttpMethod.PUT, BASE, tokenA, Map.of("token", valor));

        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody()).containsEntry("title", "Token do Notion inválido");
        assertThat(NOTION.chamadas).isEmpty();
        assertThat(conexoes(usuarioA)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"baseId,37", "prazo,101", "estimativa,101", "conclusao,101"})
    void idLongoDemaisDeveDar400SemChamarONotion(String campo, int tamanho) {
        conectar(tokenA);
        NOTION.chamadas.clear();
        Map<String, Object> pedido = pedido();
        pedido.put(campo, "a".repeat(tamanho));

        ResponseEntity<Map> response = chamar(HttpMethod.POST, BASE + "/importacoes", tokenA, pedido);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(NOTION.chamadas).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"/previa", "/importacoes"})
    void segundaLeituraSimultaneaDoMesmoUsuarioDeveDar409SemAfetarOutros(String caminho) throws Exception {
        conectar(tokenA);
        conectar(tokenB);
        NOTION.linhas.add(linha("p1", "A"));
        CountDownLatch lendo = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        AtomicBoolean segurar = new AtomicBoolean(true);
        NOTION.resposta = c -> {
            if (segurar.getAndSet(false)) {
                lendo.countDown();
                esperar(liberar);
            }
            return NOTION.padrao(c);
        };
        CompletableFuture<ResponseEntity<Map>> primeira = CompletableFuture
                .supplyAsync(() -> chamar(HttpMethod.POST, BASE + "/previa", tokenA, pedido()));
        assertThat(lendo.await(10, TimeUnit.SECONDS)).isTrue();

        // O servidor simulado atende uma chamada por vez: a do outro usuário só termina depois de liberar.
        CompletableFuture<ResponseEntity<Map>> outro = CompletableFuture
                .supplyAsync(() -> chamar(HttpMethod.POST, BASE + "/previa", tokenB, pedido()));
        ResponseEntity<Map> segunda = chamar(HttpMethod.POST, BASE + caminho, tokenA, pedido());
        liberar.countDown();

        assertThat(segunda.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(segunda.getBody()).containsEntry("title", "Importação do Notion em andamento");
        assertThat(tarefas(usuarioA)).isZero();
        assertThat(primeira.get(10, TimeUnit.SECONDS).getStatusCode()).isEqualTo(OK);
        assertThat(outro.get(10, TimeUnit.SECONDS).getStatusCode()).isEqualTo(OK);
        assertThat(importar(tokenA).getStatusCode()).isEqualTo(CREATED);
    }

    @Test
    void falhaNaLeituraDeveLiberarAProximaTentativa() {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "A"));
        NOTION.resposta = c -> falha(INTERNAL_SERVER_ERROR);
        assertThat(importar(tokenA).getStatusCode()).isEqualTo(BAD_GATEWAY);
        NOTION.resposta = NOTION::padrao;

        assertThat(importar(tokenA).getStatusCode()).isEqualTo(CREATED);
    }

    @Test
    void importacaoDeVariasLinhasDeveAgendarAAgendaUmaVezENenhumaSemTarefaNova() {
        conectar(tokenA);
        for (int i = 0; i < 20; i++) {
            NOTION.linhas.add(linha("p" + i, "Tarefa " + i));
        }

        assertThat(importar(tokenA).getBody()).containsEntry("criadas", 20);
        verify(agenda, times(1)).agendar(usuarioA);

        assertThat(importar(tokenA).getBody()).containsEntry("criadas", 0);
        verify(agenda, times(1)).agendar(usuarioA);
    }

    /** Plano aprovado hoje: a importação replaneja uma vez, não uma por tarefa. */
    @Test
    void importarComPlanoAprovadoDeveGerarUmaUnicaProposta() {
        conectar(tokenA);
        aprovarPlanoDeHoje(usuarioA);
        for (int i = 0; i < 500; i++) {
            NOTION.linhas.add(linha("p" + i, "Tarefa " + i));
        }

        long inicio = System.nanoTime();
        assertThat(importar(tokenA).getBody()).containsEntry("criadas", 500);
        System.out.println("Importação de 500 tarefas com plano aprovado: "
                + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio) + " ms");

        verify(geracao, times(1)).gerarProposta(eq(usuarioA), any());
    }

    @Test
    void importarSoComPrazosForaDaJanelaAprovadaNaoDeveGerarProposta() {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "A", data("2027-01-12", null)));
        jdbc.update("""
                INSERT INTO plano (id, usuario_id, data, versao, status, tem_conflito, gerado_em, created_at,
                                   updated_at)
                VALUES (?, ?, DATE '2027-02-01', 1, 'APROVADO', false, now(), now(), now())
                """, UUID.randomUUID(), usuarioA);

        assertThat(importar(tokenA).getBody()).containsEntry("criadas", 1);

        verify(geracao, never()).gerarProposta(eq(usuarioA), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void tokenVazioDeveDar400SemChamarONotion(String valor) {
        ResponseEntity<Map> response = chamar(HttpMethod.PUT, BASE, tokenA, Map.of("token", valor));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Dados inválidos");
        assertThat(NOTION.chamadas).isEmpty();
        assertThat(conexoes(usuarioA)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"GET,''", "PUT,''", "DELETE,''", "GET,/bases", "GET,/bases/11111111-1111-1111-1111-111111111111/colunas", "POST,/previa",
            "POST,/importacoes"})
    void semLoginDeveDar401(String metodo, String caminho) {
        ResponseEntity<Map> response = chamar(HttpMethod.valueOf(metodo), BASE + caminho, null,
                Map.of("token", "x", "baseId", "11111111-1111-1111-1111-111111111111", "unidade", "MINUTOS"));

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(NOTION.chamadas).isEmpty();
    }

    @Test
    void desconectarDeveApagarSoADoProprioUsuarioEASegundaDar409() {
        conectar(tokenA);
        conectar(tokenB);

        assertThat(chamar(HttpMethod.DELETE, BASE, tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);
        ResponseEntity<Map> repetida = chamar(HttpMethod.DELETE, BASE, tokenA, null);

        assertThat(repetida.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(repetida.getBody()).containsEntry("title", "Notion não conectado");
        assertThat(conexoes(usuarioA)).isZero();
        assertThat(conexoes(usuarioB)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"GET,/bases", "GET,/bases/11111111-1111-1111-1111-111111111111/colunas", "POST,/previa", "POST,/importacoes"})
    void usuarioSemConexaoNaoDeveUsarOTokenDeOutro(String metodo, String caminho) {
        conectar(tokenA);
        NOTION.chamadas.clear();

        ResponseEntity<Map> response = chamar(HttpMethod.valueOf(metodo), BASE + caminho, tokenB, pedido());

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Notion não conectado");
        assertThat(NOTION.chamadas).isEmpty();
        assertThat(tarefas(usuarioB)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"GET,/bases", "GET,/bases/11111111-1111-1111-1111-111111111111/colunas", "POST,/previa", "POST,/importacoes"})
    void acessoRevogadoDepoisDeveDar409SemCriarTarefa(String metodo, String caminho) {
        conectar(tokenA);
        NOTION.resposta = c -> falha(UNAUTHORIZED);

        ResponseEntity<Map> response = chamar(HttpMethod.valueOf(metodo), BASE + caminho, tokenA, pedido());

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Acesso ao Notion revogado");
        assertThat(tarefas(usuarioA)).isZero();
    }

    // ---------- bases e colunas ----------

    @Test
    void deveListarAsBases() {
        conectar(tokenA);

        ResponseEntity<List> response = restTemplate.exchange(BASE + "/bases", HttpMethod.GET,
                new HttpEntity<>(headers(tokenA)), List.class);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsExactly(Map.of("id", "11111111-1111-1111-1111-111111111111", "nome", "Faculdade"));
    }

    @Test
    void colunasDevemVirAgrupadasPorUso() {
        conectar(tokenA);

        ResponseEntity<Map> response = chamar(HttpMethod.GET, BASE + "/bases/11111111-1111-1111-1111-111111111111/colunas", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody())
                .containsEntry("titulo", Map.of("id", "title", "nome", "Nome"))
                .containsEntry("prazo", List.of(Map.of("id", "praz", "nome", "Entrega")))
                .containsEntry("estimativa", List.of(Map.of("id", "esti", "nome", "Estimativa")));
        assertThat((List<Object>) response.getBody().get("conclusao")).containsExactlyInAnyOrder(
                Map.of("id", "situ", "nome", "Situação"), Map.of("id", "chk", "nome", "Feito"));
    }

    @Test
    void baseInacessivelDeveDar422() {
        conectar(tokenA);
        NOTION.resposta = c -> falha(NOT_FOUND);

        ResponseEntity<Map> response = chamar(HttpMethod.GET, BASE + "/bases/22222222-2222-2222-2222-222222222222/colunas", tokenA, null);

        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody()).containsEntry("title", "Base não encontrada no Notion");
    }

    @ParameterizedTest
    @CsvSource({"prazo,esti", "prazo,sumiu", "estimativa,praz", "conclusao,nota", "conclusao,sumiu"})
    void colunaRemovidaOuDeOutroTipoDeveDar422SemCriar(String campo, String coluna) {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "A"));
        Map<String, Object> pedido = pedido();
        pedido.put(campo, coluna);

        ResponseEntity<Map> response = chamar(HttpMethod.POST, BASE + "/importacoes", tokenA, pedido);

        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody()).containsEntry("title", "Coluna inválida");
        assertThat(tarefas(usuarioA)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"baseId,", "unidade,", "unidade,DIAS"})
    void pedidoMalformadoDeveDar400SemChamarONotion(String campo, String valor) {
        conectar(tokenA);
        NOTION.chamadas.clear();
        Map<String, Object> pedido = pedido();
        pedido.put(campo, valor);

        ResponseEntity<Map> response = chamar(HttpMethod.POST, BASE + "/importacoes", tokenA, pedido);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(NOTION.chamadas).isEmpty();
        assertThat(tarefas(usuarioA)).isZero();
    }

    // ---------- prévia e importação ----------

    @Test
    void previaDeveDescreverAsLinhasSemGravar() {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "Relatório", data("2027-01-12", null), numero("90")));
        NOTION.linhas.add(linha("p2", "Feita", status("o-feito")));
        NOTION.linhas.add(linha("p3", " "));

        ResponseEntity<Map> response = chamar(HttpMethod.POST, BASE + "/previa", tokenA, pedido());

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("restantes", 0).containsEntry("leituraParcial", false);
        assertThat((List<Object>) response.getBody().get("novas")).containsExactly(Map.of(
                "titulo", "Relatório", "prazo", "2027-01-13T02:59:00Z", "duracaoMinutos", 90, "avisos", List.of()));
        assertThat((List<Map<String, Object>>) response.getBody().get("ignoradas"))
                .extracting(i -> i.get("motivo")).containsExactly("CONCLUIDA", "SEM_TITULO");
        assertThat(tarefas(usuarioA)).isZero();
    }

    @Test
    void previaDeBaseVaziaDeveVirZerada() {
        conectar(tokenA);

        ResponseEntity<Map> response = chamar(HttpMethod.POST, BASE + "/previa", tokenA, pedido());

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("novas", List.of()).containsEntry("ignoradas", List.of());
    }

    @Test
    void deveImportarComoTarefaPendenteDePrioridadeMedia() {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "Relatório", data("2027-01-10", "2027-01-12"), numero("1.5")));
        NOTION.linhas.add(linha("p2", "Antiga", data("2026-12-01", null)));
        NOTION.linhas.add(linha("p3", "Marcada", caixa(true)));
        Map<String, Object> pedido = pedido();
        pedido.put("unidade", "HORAS");
        pedido.put("conclusao", "chk");

        ResponseEntity<Map> response = chamar(HttpMethod.POST, BASE + "/importacoes", tokenA, pedido);

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody()).containsEntry("criadas", 2).containsEntry("ignoradas", 1)
                .containsEntry("restantes", 0).containsEntry("leituraParcial", false);
        assertThat(tarefa(usuarioA, "p1")).containsEntry("titulo", "Relatório").containsEntry("status", "PENDENTE")
                .containsEntry("prioridade", "MEDIA").containsEntry("duracao_minutos", 90);
        assertThat(jdbc.queryForObject("SELECT prazo FROM tarefa WHERE usuario_id = ? AND notion_page_id = 'p1'",
                java.sql.Timestamp.class, usuarioA).toInstant()).isEqualTo(Instant.parse("2027-01-13T02:59:00Z"));
        assertThat(tarefa(usuarioA, "p2")).containsEntry("prazo", null).containsEntry("duracao_minutos", 30);
    }

    @Test
    void reimportarDeveCriarSoAsNovasSemAlterarAsExistentes() {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "A"));
        importar(tokenA);
        NOTION.linhas.set(0, linha("p1", "A renomeada no Notion"));
        NOTION.linhas.add(linha("p2", "B"));

        ResponseEntity<Map> response = importar(tokenA);

        assertThat(response.getBody()).containsEntry("criadas", 1).containsEntry("ignoradas", 1);
        assertThat(tarefa(usuarioA, "p1")).containsEntry("titulo", "A");
        assertThat(tarefas(usuarioA)).isEqualTo(2);
    }

    @Test
    void tarefaApagadaNaoDeveSerRecriadaNemRestaurada() {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "A"));
        importar(tokenA);
        jdbc.update("UPDATE tarefa SET deleted_at = now() WHERE usuario_id = ?", usuarioA);

        ResponseEntity<Map> response = importar(tokenA);

        assertThat(response.getBody()).containsEntry("criadas", 0).containsEntry("ignoradas", 1);
        assertThat(tarefas(usuarioA)).isEqualTo(1);
        assertThat(tarefa(usuarioA, "p1").get("deleted_at")).isNotNull();
    }

    @Test
    void outroUsuarioDeveReceberAPropriaTarefa() {
        conectar(tokenA);
        conectar(tokenB);
        NOTION.linhas.add(linha("p1", "A"));
        importar(tokenA);

        assertThat(importar(tokenB).getBody()).containsEntry("criadas", 1);
        assertThat(tarefas(usuarioA)).isEqualTo(1);
        assertThat(tarefas(usuarioB)).isEqualTo(1);
    }

    /** Uma transação aberta segura a página p2: a importação não a vê ao ler e colide ao gravar. */
    @Test
    void importacaoConcorrenteDeveDar409SemCriarNada() throws Exception {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "A"));
        NOTION.linhas.add(linha("p2", "B"));

        ResponseEntity<Map> response;
        try (Connection outra = dataSource.getConnection()) {
            outra.setAutoCommit(false);
            try (PreparedStatement insert = outra.prepareStatement("""
                    INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, status, duracao_minutos,
                                        created_at, updated_at, notion_page_id)
                    VALUES (?, ?, 'da outra', '', 'MEDIA', 'PENDENTE', 30, now(), now(), 'p2')
                    """)) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, usuarioA);
                insert.executeUpdate();
            }
            CompletableFuture<ResponseEntity<Map>> perdedora = CompletableFuture.supplyAsync(() -> importar(tokenA));
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'",
                    Long.class) == 0) {
                assertThat(System.nanoTime()).as("importação não chegou a gravar").isLessThan(limite);
                Thread.sleep(20);
            }
            outra.commit();
            response = perdedora.get(10, TimeUnit.SECONDS);
        }

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Importação concorrente do Notion");
        assertThat(tarefas(usuarioA)).isEqualTo(1);
    }

    @Test
    void falhaNoMeioDaPaginacaoDeveDar502SemCriarNada() {
        conectar(tokenA);
        NOTION.resposta = c -> !c.ehConsulta() ? NOTION.padrao(c)
                : c.corpo().contains("start_cursor") ? falha(INTERNAL_SERVER_ERROR)
                : pagina(List.of(linha("p1", "A")), "100");

        ResponseEntity<Map> response = importar(tokenA);

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "Notion indisponível");
        assertThat(tarefas(usuarioA)).isZero();
    }

    @Test
    void limiteComEsperaLongaDeveDar429SemCriarNada() {
        conectar(tokenA);
        NOTION.resposta = c -> c.ehConsulta() ? limite("60") : NOTION.padrao(c);

        ResponseEntity<Map> response = importar(tokenA);

        assertThat(response.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(response.getBody()).containsEntry("title", "Notion ocupado");
        assertThat(tarefas(usuarioA)).isZero();
    }

    @Test
    void deveCriar500PorVezEOResto120NaSegunda() {
        conectar(tokenA);
        for (int i = 0; i < 620; i++) {
            NOTION.linhas.add(linha("p" + i, "Tarefa " + i));
        }

        long inicio = System.nanoTime();
        ResponseEntity<Map> primeira = importar(tokenA);
        System.out.println("Importação de 500 tarefas: " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio) + " ms");

        assertThat(primeira.getBody()).containsEntry("criadas", 500).containsEntry("restantes", 120);
        assertThat(importar(tokenA).getBody()).containsEntry("criadas", 120).containsEntry("restantes", 0);
        assertThat(tarefas(usuarioA)).isEqualTo(620);
    }

    // ---------- export e exclusão ----------

    @Test
    void exportDeveTrazerConexaoEPaginaSemToken() {
        conectar(tokenA);
        NOTION.linhas.add(linha("p1", "A"));
        importar(tokenA);

        Map<?, ?> export = chamar(HttpMethod.GET, "/me/export", tokenA, null).getBody();

        assertThat((Map<String, Object>) export.get("notion")).containsExactly(
                Map.entry("conectadoEm", "2026-12-23T15:00:00Z"));
        assertThat((List<Map<String, Object>>) export.get("tarefas")).singleElement()
                .satisfies(t -> assertThat(t).containsEntry("notionPageId", "p1"));
        assertThat(export.toString()).doesNotContain(NotionFalso.TOKEN).doesNotContain(gravado(usuarioA));
        assertThat(chamar(HttpMethod.GET, "/me/export", tokenB, null).getBody().get("notion")).isNull();
    }

    @Test
    void excluirContaDeveApagarAConexao() {
        conectar(tokenA);

        assertThat(chamar(HttpMethod.DELETE, "/me", tokenA, Map.of("senhaAtual", SENHA)).getStatusCode())
                .isEqualTo(NO_CONTENT);

        assertThat(conexoes(usuarioA)).isZero();
    }

    private void aprovarPlanoDeHoje(UUID usuario) {
        jdbc.update("""
                INSERT INTO plano (id, usuario_id, data, versao, status, tem_conflito, gerado_em, created_at,
                                   updated_at)
                VALUES (?, ?, DATE '2026-12-23', 1, 'APROVADO', false, now(), now(), now())
                """, UUID.randomUUID(), usuario);
    }

    private static void esperar(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Map<String, Object> pedido() {
        Map<String, Object> pedido = new HashMap<>();
        pedido.put("baseId", "11111111-1111-1111-1111-111111111111");
        pedido.put("prazo", "praz");
        pedido.put("estimativa", "esti");
        pedido.put("unidade", "MINUTOS");
        pedido.put("conclusao", "situ");
        return pedido;
    }

    private void conectar(String token) {
        assertThat(chamar(HttpMethod.PUT, BASE, token, Map.of("token", NotionFalso.TOKEN)).getStatusCode())
                .isEqualTo(OK);
    }

    private ResponseEntity<Map> importar(String token) {
        return chamar(HttpMethod.POST, BASE + "/importacoes", token, pedido());
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        return restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class)
                .getBody().get("accessToken").toString();
    }

    private UUID idDe(String token) {
        return UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
    }

    private ResponseEntity<Map> chamar(HttpMethod method, String path, String token, Object corpo) {
        return restTemplate.exchange(path, method, new HttpEntity<>(corpo, headers(token)), Map.class);
    }

    private static HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private long conexoes(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM notion_conexao WHERE usuario_id = ?", Long.class, usuario);
    }

    private String gravado(UUID usuario) {
        return jdbc.queryForObject("SELECT token_cifrado FROM notion_conexao WHERE usuario_id = ?",
                String.class, usuario);
    }

    private long tarefas(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ?", Long.class, usuario);
    }

    private Map<String, Object> tarefa(UUID usuario, String pagina) {
        return jdbc.queryForMap("SELECT * FROM tarefa WHERE usuario_id = ? AND notion_page_id = ?", usuario, pagina);
    }
}
