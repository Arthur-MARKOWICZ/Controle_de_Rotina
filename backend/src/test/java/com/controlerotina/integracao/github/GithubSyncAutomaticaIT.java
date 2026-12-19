package com.controlerotina.integracao.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.github.webhook.GithubWebhookAssinatura;

/**
 * Sincronização automática (#194) ponta a ponta com o GitHub simulado: opções do projeto, tarefa → issue
 * (assíncrona, pós-commit), issue → tarefa (webhook) e as quatro combinações sem loop.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class GithubSyncAutomaticaIT {

    private static final String SENHA = "Senha@123";
    private static final String API = "https://api.github.test";
    private static final String SECRET = "sync-auto-secret";
    private static final long APP_ID = 4242;
    private static final long REPO_ID = 10;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    static final RestClient.Builder BUILDER = RestClient.builder();
    static final MockRestServiceServer GITHUB = MockRestServiceServer.bindTo(BUILDER).ignoreExpectOrder(true).build();

    @DynamicPropertySource
    static void github(DynamicPropertyRegistry registry) {
        registry.add("app.github.app-id", () -> String.valueOf(APP_ID));
        registry.add("app.github.slug", () -> "controle-rotina-teste");
        registry.add("app.github.private-key", ChavesGithubTeste::pemPkcs8);
        registry.add("app.github.webhook-secret", () -> SECRET);
        registry.add("app.github.api-url", () -> API);
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        RestClient.Builder githubBuilder() {
            return BUILDER;
        }
    }

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;

    private String token;
    private UUID usuario;
    private String repo;
    private long installation;
    private final AtomicInteger issuesCriadas = new AtomicInteger();

    @BeforeEach
    void setUp() {
        GITHUB.reset();
        issuesCriadas.set(0);
        repo = "dono/app-" + UUID.randomUUID().toString().substring(0, 8);
        token = cadastrarELogar("sync-" + UUID.randomUUID() + "@email.com");
        usuario = UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
        installation = 1 + Math.abs(UUID.randomUUID().getMostSignificantBits() % 2_000_000_000L);
        jdbc.update("INSERT INTO github_instalacao (id, usuario_id, installation_id, conta, created_at) VALUES (?, ?, ?, 'dono', now())",
                UUID.randomUUID(), usuario, installation);
    }

    // ---------- opções do projeto (PATCH /projetos/{id}) ----------

    @Test
    void projetoNovoDeveNascerComAsDuasOpcoesDesligadas() {
        ResponseEntity<Map> criado = chamar(HttpMethod.POST, "/projetos", token, Map.of("nome", "P"));

        assertThat(criado.getStatusCode()).isEqualTo(CREATED);
        assertThat(criado.getBody()).containsEntry("githubCriarTarefaAuto", false)
                .containsEntry("githubCriarIssueAuto", false);
    }

    @Test
    void ligarTarefaAutoNaoDeveLigarIssueAutoEPersistirNoGet() {
        UUID projeto = projetoComRepo();

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarTarefaAuto", true));

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(resposta.getBody()).containsEntry("githubCriarTarefaAuto", true).containsEntry("githubCriarIssueAuto", false);
        assertThat(chamar(HttpMethod.GET, "/projetos/" + projeto, token, null).getBody())
                .containsEntry("githubCriarTarefaAuto", true).containsEntry("githubCriarIssueAuto", false);
    }

    @Test
    void ligarIssueAutoComPermissaoDeveLigarSemMexerNaTarefaAuto() {
        UUID projeto = projetoComRepo();
        instalacaoComPermissao("{\"id\":" + installation + ",\"account\":{\"login\":\"dono\"},\"permissions\":{\"issues\":\"write\"}}");
        repoNaInstalacao(true);

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarIssueAuto", true));

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(resposta.getBody()).containsEntry("githubCriarIssueAuto", true).containsEntry("githubCriarTarefaAuto", false);
    }

    @Test
    void ligarIssueAutoEmRepoPublicoComAckDeveLigar() {
        UUID projeto = projetoComRepo();
        instalacaoComPermissao("{\"id\":" + installation + ",\"account\":{\"login\":\"dono\"},\"permissions\":{\"issues\":\"write\"}}");
        repoNaInstalacao(false);

        ResponseEntity<Map> resposta = patch(projeto, Map.of(
                "githubCriarIssueAuto", true, "githubCriarIssueAutoAckPublico", true));

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(resposta.getBody()).containsEntry("githubCriarIssueAuto", true);
        assertThat(resposta.getBody()).doesNotContainKey("githubCriarIssueAutoAckPublico");
    }

    @Test
    void ligarIssueAutoEmRepoPublicoSemAckDeveDar422EFicarDesligada() {
        UUID projeto = projetoComRepo();
        instalacaoComPermissao("{\"id\":" + installation + ",\"account\":{\"login\":\"dono\"},\"permissions\":{\"issues\":\"write\"}}");
        repoNaInstalacao(false);

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarIssueAuto", true));

        assertThat(resposta.getStatusCode()).isEqualTo(UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("title", "Confirmação de repositório público ausente");
        assertThat(flags(projeto)).containsEntry("github_criar_issue_auto", false);
    }

    @Test
    void patchSemAsOpcoesNaoDeveMexerNelas() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, true);

        ResponseEntity<Map> resposta = patch(projeto, Map.of("nome", "Renomeado"));

        assertThat(resposta.getBody()).containsEntry("nome", "Renomeado")
                .containsEntry("githubCriarTarefaAuto", true).containsEntry("githubCriarIssueAuto", true);
    }

    @Test
    void trocarDeRepoDeveZerarAsOpcoes() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, true);
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"ghs_t\",\"expires_at\":\"2999-01-01T00:00:00Z\"}", MediaType.APPLICATION_JSON));
        GITHUB.expect(manyTimes(), requestTo(org.hamcrest.Matchers.startsWith(API + "/installation/repositories")))
                .andRespond(withSuccess("{\"total_count\":1,\"repositories\":[{\"id\":11,\"full_name\":\"dono/outro\",\"private\":true}]}",
                        MediaType.APPLICATION_JSON));

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubRepoId", 11));

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(resposta.getBody()).containsEntry("githubRepo", "dono/outro")
                .containsEntry("githubCriarTarefaAuto", false).containsEntry("githubCriarIssueAuto", false);
    }

    @Test
    void desligarORepoDeveZerarAsOpcoes() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, true);
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("githubRepoId", null);

        ResponseEntity<Map> resposta = patch(projeto, corpo);

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(resposta.getBody()).containsEntry("githubCriarTarefaAuto", false).containsEntry("githubCriarIssueAuto", false);
    }

    @Test
    void ligarSemRepoDeveDar422SemMudarOEstado() {
        UUID projeto = UUID.fromString(chamar(HttpMethod.POST, "/projetos", token, Map.of("nome", "Sem repo"))
                .getBody().get("id").toString());

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarTarefaAuto", true));

        assertThat(resposta.getStatusCode()).isEqualTo(UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("title", "Projeto sem repositório do GitHub");
        assertThat(flags(projeto)).containsEntry("github_criar_tarefa_auto", false);
    }

    @Test
    void ligarIssueAutoSemPermissaoDeveDar422ComTituloEFicarDesligada() {
        UUID projeto = projetoComRepo();
        instalacaoComPermissao("{\"id\":" + installation + ",\"account\":{\"login\":\"dono\"},\"permissions\":{\"issues\":\"read\"}}");

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarIssueAuto", true));

        assertThat(resposta.getStatusCode()).isEqualTo(UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("title", "Permissão do GitHub ausente");
        assertThat(flags(projeto)).containsEntry("github_criar_issue_auto", false);
    }

    @Test
    void ligarIssueAutoComGithubIndisponivelDeveDar502ENaoMudar() {
        UUID projeto = projetoComRepo();
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarIssueAuto", true));

        assertThat(resposta.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(flags(projeto)).containsEntry("github_criar_issue_auto", false);
    }

    @Test
    void desligarIssueAutoComGithubForaDoArDeveFuncionar() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, false, true);
        // nenhuma expectativa no GITHUB: qualquer chamada falharia o teste

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarIssueAuto", false));

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(resposta.getBody()).containsEntry("githubCriarIssueAuto", false);
    }

    @Test
    void projetoDeOutroUsuarioDeveDar404SemMudarNada() {
        UUID projeto = projetoComRepo();
        String outro = cadastrarELogar("outro-" + UUID.randomUUID() + "@email.com");

        ResponseEntity<Map> resposta = chamar(HttpMethod.PATCH, "/projetos/" + projeto, outro,
                Map.of("githubCriarTarefaAuto", true));

        assertThat(resposta.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(flags(projeto)).containsEntry("github_criar_tarefa_auto", false);
    }

    @Test
    void tipoInvalidoNaOpcaoDeveDar400() {
        UUID projeto = projetoComRepo();

        ResponseEntity<Map> resposta = patch(projeto, Map.of("githubCriarTarefaAuto", "sim"));

        assertThat(resposta.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(flags(projeto)).containsEntry("github_criar_tarefa_auto", false);
    }

    // ---------- tarefa -> issue ----------

    @Test
    void tarefaCriadaComOpcaoLigadaDeveGerarAIssueEVincular() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, false, true);
        esperarGithub(HttpStatus.CREATED);

        UUID tarefa = criarTarefa(projeto, "Corrigir login", "Ver sessão");

        aguardar(() -> vinculada(tarefa));
        assertThat(chamar(HttpMethod.GET, "/tarefas/" + tarefa, token, null).getBody())
                .containsEntry("githubRepo", repo).containsEntry("githubIssueNumero", 42)
                .containsEntry("githubIssueAutoErro", null);
        assertThat(issuesCriadas.get()).isEqualTo(1);
    }

    @Test
    void falhaDoGithubNaoDesfazATarefaERegistraOCodigo() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, false, true);
        esperarGithub(HttpStatus.INTERNAL_SERVER_ERROR);

        UUID tarefa = criarTarefa(projeto, "Tarefa", "d");

        aguardar(() -> erroAuto(tarefa) != null);
        assertThat(erroAuto(tarefa)).isEqualTo("GITHUB_INDISPONIVEL");
        Map<String, Object> lida = chamar(HttpMethod.GET, "/tarefas/" + tarefa, token, null).getBody();
        assertThat(lida).containsEntry("githubIssueAutoErro", "GITHUB_INDISPONIVEL").containsEntry("githubRepo", null);
        assertThat(lida.get("status")).isEqualTo("PENDENTE");
    }

    @Test
    void permissaoRevogadaDepoisDeLigarDeveRegistrarPermissaoAusente() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, false, true);
        esperarGithub(HttpStatus.FORBIDDEN);

        UUID tarefa = criarTarefa(projeto, "Tarefa", "d");

        aguardar(() -> erroAuto(tarefa) != null);
        assertThat(erroAuto(tarefa)).isEqualTo("PERMISSAO_AUSENTE");
        assertThat(vinculada(tarefa)).isFalse();
    }

    @Test
    void criacaoManualDepoisDaFalhaDeveVincularELimparOErro() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, false, true);
        esperarGithub(HttpStatus.INTERNAL_SERVER_ERROR);
        UUID tarefa = criarTarefa(projeto, "Tarefa", "d");
        aguardar(() -> erroAuto(tarefa) != null);
        GITHUB.reset();
        esperarGithub(HttpStatus.CREATED);

        ResponseEntity<Map> manual = chamar(HttpMethod.POST, "/tarefas/" + tarefa + "/github-issue", token, null);

        assertThat(manual.getStatusCode()).isEqualTo(CREATED);
        assertThat(manual.getBody()).containsEntry("githubIssueAutoErro", null).containsEntry("githubIssueNumero", 42);
        assertThat(erroAuto(tarefa)).isNull();
    }

    @Test
    void opcaoDesligadaNaoDeveEnviarNadaAoGithub() throws Exception {
        UUID projeto = projetoComRepo();
        // nenhuma expectativa: qualquer chamada ao GitHub derrubaria o teste

        UUID tarefa = criarTarefa(projeto, "Tarefa", "d");
        Thread.sleep(500);

        assertThat(vinculada(tarefa)).isFalse();
        assertThat(erroAuto(tarefa)).isNull();
        assertThat(issuesCriadas.get()).isZero();
    }

    @Test
    void tarefaSemProjetoOuComProjetoSemRepoNaoDeveGerarIssue() throws Exception {
        UUID semRepo = UUID.fromString(chamar(HttpMethod.POST, "/projetos", token, Map.of("nome", "Sem repo"))
                .getBody().get("id").toString());

        ResponseEntity<Map> avulsa = chamar(HttpMethod.POST, "/tarefas", token, Map.of("titulo", "Avulsa", "duracaoMinutos", 30));
        UUID noProjeto = criarTarefa(semRepo, "No projeto", "d");
        Thread.sleep(500);

        assertThat(avulsa.getStatusCode()).isEqualTo(CREATED);
        assertThat(vinculada(noProjeto)).isFalse();
        assertThat(erroAuto(noProjeto)).isNull();
    }

    // ---------- issue -> tarefa (webhook) ----------

    @Test
    void issueAbertaComOpcaoLigadaDeveCriarTarefaVinculadaESemSugestao() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, false);

        assertThat(webhook("d-" + UUID.randomUUID(), abrir(500, 7, "Da issue", "corpo", null)).getStatusCode())
                .isEqualTo(NO_CONTENT);

        Map<String, Object> tarefa = jdbc.queryForMap(
                "SELECT titulo, descricao, status, projeto_id, github_repo, github_issue_numero, github_issue_id, prioridade, duracao_minutos "
                        + "FROM tarefa WHERE usuario_id = ?", usuario);
        assertThat(tarefa).containsEntry("titulo", "Da issue").containsEntry("descricao", "corpo")
                .containsEntry("status", "PENDENTE").containsEntry("github_repo", repo)
                .containsEntry("github_issue_numero", 7).containsEntry("github_issue_id", 500L)
                .containsEntry("prioridade", "MEDIA").containsEntry("duracao_minutos", 30);
        assertThat(tarefa.get("projeto_id")).isEqualTo(projeto);
        assertThat(sugestoes()).isZero();
    }

    @Test
    void deliveriesConcorrentesDaMesmaIssueDevemCriarUmaTarefaSemSugestaoERespon2xxNosDois() throws Exception {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, false);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // várias rodadas: a janela entre a checagem "já ligada" e o INSERT é curta
            for (int rodada = 0; rodada < 5; rodada++) {
                String corpo = abrir(700 + rodada, 30 + rodada, "Corrida " + rodada, "c", null);
                CountDownLatch largada = new CountDownLatch(1);
                List<Future<ResponseEntity<Void>>> respostas = List.of(
                        pool.submit(() -> { largada.await(); return webhook("d-" + UUID.randomUUID(), corpo); }),
                        pool.submit(() -> { largada.await(); return webhook("d-" + UUID.randomUUID(), corpo); }));
                largada.countDown();
                for (Future<ResponseEntity<Void>> r : respostas) {
                    assertThat(r.get().getStatusCode().is2xxSuccessful()).isTrue();
                }
                assertThat(tarefas()).isEqualTo(rodada + 1);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(sugestoes()).isZero();
        // nenhum delivery perdido: a transação do webhook não virou rollback-only
        assertThat(jdbc.queryForObject("SELECT count(*) FROM github_webhook_delivery", Long.class)).isGreaterThanOrEqualTo(10);
    }

    @Test
    void issueAbertaComOpcaoDesligadaDeveCriarSugestaoENaoTarefa() {
        projetoComRepo();

        webhook("d-" + UUID.randomUUID(), abrir(501, 8, "Sugerida", "c", null));

        assertThat(sugestoes()).isEqualTo(1);
        assertThat(tarefas()).isZero();
    }

    @Test
    void redeliveryDaMesmaIssueNaoDeveDuplicarTarefa() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, false);
        String delivery = "d-" + UUID.randomUUID();
        String corpo = abrir(502, 9, "Uma", "c", null);

        webhook(delivery, corpo);
        webhook(delivery, corpo);
        assertThat(webhook("d-" + UUID.randomUUID(), corpo).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(tarefas()).isEqualTo(1);
        assertThat(sugestoes()).isZero();
    }

    @Test
    void issueAbertaComProjetoArquivadoDeveCriarSugestao() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, false);
        jdbc.update("UPDATE projeto SET status = 'ARQUIVADO' WHERE id = ?", projeto);

        webhook("d-" + UUID.randomUUID(), abrir(503, 10, "Arquivado", "c", null));

        assertThat(tarefas()).isZero();
        assertThat(sugestoes()).isEqualTo(1);
    }

    @Test
    void issueDoProprioAppNaoDeveCriarTarefaNemSugestao() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, true);

        webhook("d-" + UUID.randomUUID(), abrir(504, 11, "Do app", "c", APP_ID));

        assertThat(tarefas()).isZero();
        assertThat(sugestoes()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"OWNER", "MEMBER", "COLLABORATOR"})
    void issueAbertaPorAutorConfiavelComOpcaoLigadaDeveCriarTarefaSemSugestao(String associacao) {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, false);

        assertThat(webhook("d-" + UUID.randomUUID(), abrir(800, 80, "Confiavel", "c", null, associacao)).getStatusCode())
                .isEqualTo(NO_CONTENT);

        assertThat(tarefas()).isEqualTo(1);
        assertThat(sugestoes()).isZero();
        jdbc.update("DELETE FROM tarefa WHERE usuario_id = ?", usuario);
    }

    @ParameterizedTest
    @ValueSource(strings = {"NONE", "CONTRIBUTOR", "FIRST_TIMER"})
    @NullSource
    void issueAbertaPorAutorNaoConfiavelComOpcaoLigadaDeveCriarSugestaoSemTarefa(String associacao) {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, false);

        webhook("d-" + UUID.randomUUID(), abrir(801, 81, "Externa", "c", null, associacao));

        assertThat(sugestoes()).isEqualTo(1);
        assertThat(tarefas()).isZero();
        jdbc.update("DELETE FROM github_sugestao WHERE usuario_id = ?", usuario);
    }

    // ---------- as quatro combinações, sem loop ----------

    @Test
    void ambasLigadasTarefaCriadaNoAppGeraUmaIssueEOWebhookDelaNaoGeraOutraTarefa() {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, true);
        esperarGithub(HttpStatus.CREATED);

        UUID tarefa = criarTarefa(projeto, "No app", "d");
        aguardar(() -> vinculada(tarefa));
        webhook("d-" + UUID.randomUUID(), abrir(90_042, 42, "No app", "d", APP_ID));
        // o mesmo evento chegando antes do vínculo (sem o sinal do App) também não duplica: a tarefa já está ligada
        webhook("d-" + UUID.randomUUID(), abrir(90_042, 42, "No app", "d", null));

        assertThat(tarefas()).isEqualTo(1);
        assertThat(issuesCriadas.get()).isEqualTo(1);
        assertThat(sugestoes()).isZero();
    }

    @Test
    void ambasLigadasIssueAbertaNoGithubGeraUmaTarefaSemNovaIssue() throws Exception {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, true);
        esperarGithub(HttpStatus.CREATED);

        webhook("d-" + UUID.randomUUID(), abrir(600, 20, "Do GitHub", "c", null));
        Thread.sleep(500);

        assertThat(tarefas()).isEqualTo(1);
        assertThat(issuesCriadas.get()).isZero();
        assertThat(sugestoes()).isZero();
        assertThat(jdbc.queryForObject("SELECT github_issue_auto_erro FROM tarefa WHERE usuario_id = ?", String.class, usuario)).isNull();
    }

    @Test
    void soTarefaParaIssueLigadaIssueAbertaNoGithubGeraSugestaoSemTarefaNemIssue() throws Exception {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, false, true);
        esperarGithub(HttpStatus.CREATED);

        webhook("d-" + UUID.randomUUID(), abrir(601, 21, "Do GitHub", "c", null));
        Thread.sleep(500);

        assertThat(sugestoes()).isEqualTo(1);
        assertThat(tarefas()).isZero();
        assertThat(issuesCriadas.get()).isZero();
    }

    @Test
    void soIssueParaTarefaLigadaTarefaCriadaNoAppNaoDeveGerarIssue() throws Exception {
        UUID projeto = projetoComRepo();
        ligarFlags(projeto, true, false);

        UUID tarefa = criarTarefa(projeto, "No app", "d");
        Thread.sleep(500);

        assertThat(vinculada(tarefa)).isFalse();
        assertThat(issuesCriadas.get()).isZero();
    }

    @Test
    void ambasDesligadasMantemOComportamentoAtual() throws Exception {
        projetoComRepo();
        UUID projeto = jdbc.queryForObject("SELECT id FROM projeto WHERE usuario_id = ?", UUID.class, usuario);

        UUID tarefa = criarTarefa(projeto, "No app", "d");
        webhook("d-" + UUID.randomUUID(), abrir(602, 22, "Do GitHub", "c", null));
        Thread.sleep(500);

        assertThat(vinculada(tarefa)).isFalse();
        assertThat(sugestoes()).isEqualTo(1);
        assertThat(tarefas()).isEqualTo(1);
        assertThat(issuesCriadas.get()).isZero();
    }

    // ---------- apoio ----------

    private void esperarGithub(HttpStatus criacao) {
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"ghs_t\",\"expires_at\":\"2999-01-01T00:00:00Z\"}", MediaType.APPLICATION_JSON));
        GITHUB.expect(manyTimes(), requestTo(org.hamcrest.Matchers.startsWith(API + "/installation/repositories")))
                .andRespond(withSuccess("{\"total_count\":1,\"repositories\":[{\"id\":" + REPO_ID
                                + ",\"full_name\":\"" + repo + "\",\"private\":true}]}",
                        MediaType.APPLICATION_JSON));
        GITHUB.expect(manyTimes(), requestTo(API + "/repos/" + repo))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":" + REPO_ID + ",\"full_name\":\"" + repo + "\",\"private\":true}",
                        MediaType.APPLICATION_JSON));
        GITHUB.expect(manyTimes(), requestTo(API + "/repos/" + repo + "/issues"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(request -> {
                    if (criacao != HttpStatus.CREATED) {
                        return withStatus(criacao).createResponse(request);
                    }
                    int numero = 41 + issuesCriadas.incrementAndGet();
                    MockClientHttpResponse response = new MockClientHttpResponse(
                            ("{\"id\":" + (90_000 + numero) + ",\"number\":" + numero
                                    + ",\"html_url\":\"https://github.com/" + repo + "/issues/" + numero + "\"}")
                                    .getBytes(StandardCharsets.UTF_8), HttpStatus.CREATED);
                    response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                    return response;
                });
    }

    private void instalacaoComPermissao(String corpo) {
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(corpo, MediaType.APPLICATION_JSON));
    }

    private void repoNaInstalacao(boolean privado) {
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"ghs_t\",\"expires_at\":\"2999-01-01T00:00:00Z\"}", MediaType.APPLICATION_JSON));
        GITHUB.expect(manyTimes(), requestTo(org.hamcrest.Matchers.startsWith(API + "/installation/repositories")))
                .andRespond(withSuccess("{\"total_count\":1,\"repositories\":[{\"id\":" + REPO_ID
                                + ",\"full_name\":\"" + repo + "\",\"private\":" + privado + "}]}",
                        MediaType.APPLICATION_JSON));
    }

    private UUID projetoComRepo() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at, github_repo_id, github_repo)
                VALUES (?, ?, 'P', 'ATIVO', now(), now(), ?, ?)
                """, id, usuario, REPO_ID, repo);
        return id;
    }

    private void ligarFlags(UUID projeto, boolean tarefa, boolean issue) {
        jdbc.update("UPDATE projeto SET github_criar_tarefa_auto = ?, github_criar_issue_auto = ? WHERE id = ?",
                tarefa, issue, projeto);
    }

    private Map<String, Object> flags(UUID projeto) {
        return jdbc.queryForMap(
                "SELECT github_criar_tarefa_auto, github_criar_issue_auto FROM projeto WHERE id = ?", projeto);
    }

    private UUID criarTarefa(UUID projeto, String titulo, String descricao) {
        ResponseEntity<Map> response = chamar(HttpMethod.POST, "/tarefas", token,
                Map.of("titulo", titulo, "descricao", descricao, "duracaoMinutos", 30, "projetoId", projeto));
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private boolean vinculada(UUID tarefa) {
        return jdbc.queryForObject("SELECT github_repo FROM tarefa WHERE id = ?", String.class, tarefa) != null;
    }

    private String erroAuto(UUID tarefa) {
        return jdbc.queryForObject("SELECT github_issue_auto_erro FROM tarefa WHERE id = ?", String.class, tarefa);
    }

    private long tarefas() {
        return jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ?", Long.class, usuario);
    }

    private long sugestoes() {
        return jdbc.queryForObject("SELECT count(*) FROM github_sugestao WHERE usuario_id = ?", Long.class, usuario);
    }

    /** O listener é assíncrono e pós-commit: espera a condição aparecer no banco (até 10 s). */
    private static void aguardar(BooleanSupplier condicao) {
        long limite = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < limite) {
            if (condicao.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("condição não ocorreu em 10 s");
    }

    private String abrir(long issueId, int numero, String titulo, String corpo, Long viaApp) {
        return abrir(issueId, numero, titulo, corpo, viaApp, "OWNER");
    }

    private String abrir(long issueId, int numero, String titulo, String corpo, Long viaApp, String associacao) {
        String via = viaApp == null ? "" : ",\"performed_via_github_app\":{\"id\":" + viaApp + "}";
        String assoc = associacao == null ? "" : ",\"author_association\":\"" + associacao + "\"";
        return """
                {"action":"opened","installation":{"id":%d},
                 "repository":{"id":%d,"full_name":"%s"},
                 "issue":{"id":%d,"number":%d,"title":"%s","body":"%s","html_url":"https://github.com/%s/issues/%d"%s%s}}
                """.formatted(installation, REPO_ID, repo, issueId, numero, titulo, corpo, repo, numero, via, assoc);
    }

    private ResponseEntity<Void> webhook(String delivery, String body) {
        byte[] corpo = body.getBytes(StandardCharsets.UTF_8);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Hub-Signature-256", GithubWebhookAssinatura.assinar(corpo, SECRET));
        headers.set("X-GitHub-Delivery", delivery);
        headers.set("X-GitHub-Event", "issues");
        return restTemplate.postForEntity("/integracoes/github/webhook", new HttpEntity<>(corpo, headers), Void.class);
    }

    private ResponseEntity<Map> patch(UUID projeto, Map<String, Object> corpo) {
        return chamar(HttpMethod.PATCH, "/projetos/" + projeto, token, corpo);
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class);
        return login.getBody().get("accessToken").toString();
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
}
