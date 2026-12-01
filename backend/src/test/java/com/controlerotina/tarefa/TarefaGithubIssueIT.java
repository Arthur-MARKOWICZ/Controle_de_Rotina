package com.controlerotina.tarefa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.github.ChavesGithubTeste;

/** Prévia e criação de issue a partir da tarefa (#106), com o GitHub simulado. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class TarefaGithubIssueIT {

    private static final String SENHA = "Senha@123";
    private static final String API = "https://api.github.test";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    static final RestClient.Builder BUILDER = RestClient.builder();
    static final MockRestServiceServer GITHUB = MockRestServiceServer.bindTo(BUILDER).ignoreExpectOrder(true).build();

    @DynamicPropertySource
    static void github(DynamicPropertyRegistry registry) {
        registry.add("app.github.app-id", () -> "4242");
        registry.add("app.github.slug", () -> "controle-rotina-teste");
        registry.add("app.github.private-key", ChavesGithubTeste::pemPkcs8);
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
    private final AtomicInteger proximoNumero = new AtomicInteger(42);
    private final List<String> corposCriados = new CopyOnWriteArrayList<>();
    private final List<String> fechadas = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        GITHUB.reset();
        proximoNumero.set(42);
        corposCriados.clear();
        fechadas.clear();
        repo = "dono/app-" + UUID.randomUUID().toString().substring(0, 8);
        token = cadastrarELogar("issue-" + UUID.randomUUID() + "@email.com");
        usuario = UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
    }

    // ---------- caminho feliz ----------

    @Test
    void deveMostrarPreviaECriarIssueVinculada() {
        long installation = conectar();
        UUID projeto = projetoComRepo(10L);
        esperarGithub(installation, 10, false, HttpStatus.CREATED);
        UUID tarefa = criarTarefa(projeto, "Corrigir login", "Ver sessão expirada");

        ResponseEntity<Map> previa = chamar(HttpMethod.GET, "/tarefas/" + tarefa + "/github-issue/previa", token, null);
        assertThat(previa.getStatusCode()).isEqualTo(OK);
        assertThat(previa.getBody()).containsEntry("repo", repo).containsEntry("privado", false)
                .containsEntry("titulo", "Corrigir login").containsEntry("corpo", "Ver sessão expirada");

        ResponseEntity<Map> criada = criarIssue(tarefa, null);

        assertThat(criada.getStatusCode()).isEqualTo(CREATED);
        assertThat(criada.getBody()).containsEntry("githubRepo", repo).containsEntry("githubIssueNumero", 42)
                .containsEntry("githubIssueUrl", "https://github.com/" + repo + "/issues/42")
                .containsEntry("githubIssueId", 90_042);
        assertThat(chamar(HttpMethod.GET, "/tarefas/" + tarefa, token, null).getBody())
                .containsEntry("githubIssueNumero", 42)
                .containsEntry("githubIssueId", 90_042);
        assertThat(corposCriados).containsExactly("{\"title\":\"Corrigir login\",\"body\":\"Ver sessão expirada\"}");
    }

    // ---------- anomalias ----------

    @Test
    void doisPedidosSimultaneosDevemLigarUmaSoIssueEFecharAOutra() throws Exception {
        long installation = conectar();
        UUID projeto = projetoComRepo(10L);
        esperarGithub(installation, 10, true, HttpStatus.CREATED);
        UUID tarefa = criarTarefa(projeto, "T", "");
        CountDownLatch largada = new CountDownLatch(1);

        CompletableFuture<HttpStatus> a = CompletableFuture.supplyAsync(() -> aguardarECriar(largada, tarefa));
        CompletableFuture<HttpStatus> b = CompletableFuture.supplyAsync(() -> aguardarECriar(largada, tarefa));
        largada.countDown();

        assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(CREATED, CONFLICT);
        Integer ligada = jdbc.queryForObject("SELECT github_issue_numero FROM tarefa WHERE id = ?", Integer.class, tarefa);
        assertThat(ligada).isIn(42, 43);
        // Se o perdedor leu a tarefa depois do commit do vencedor, recebe 409 sem criar issue; senão, a órfã é fechada.
        assertThat(fechadas).hasSize(corposCriados.size() - 1).doesNotContain(String.valueOf(ligada));
    }

    @Test
    void previaNaoDeveAlterarATarefa() {
        long installation = conectar();
        UUID projeto = projetoComRepo(10L);
        esperarGithub(installation, 10, true, HttpStatus.CREATED);
        UUID tarefa = criarTarefa(projeto, "T", "");
        Object antes = jdbc.queryForObject("SELECT updated_at FROM tarefa WHERE id = ?", Object.class, tarefa);

        assertThat(chamar(HttpMethod.GET, "/tarefas/" + tarefa + "/github-issue/previa", token, null).getBody())
                .containsEntry("privado", true);
        chamar(HttpMethod.GET, "/tarefas/" + tarefa + "/github-issue/previa", token, null);

        assertThat(jdbc.queryForObject("SELECT updated_at FROM tarefa WHERE id = ?", Object.class, tarefa)).isEqualTo(antes);
        assertThat(jdbc.queryForObject("SELECT github_repo FROM tarefa WHERE id = ?", String.class, tarefa)).isNull();
        assertThat(corposCriados).isEmpty();
    }

    @Test
    void corpoVazioDeveCriarIssueSemCorpo() {
        long installation = conectar();
        UUID projeto = projetoComRepo(10L);
        esperarGithub(installation, 10, false, HttpStatus.CREATED);
        UUID tarefa = criarTarefa(projeto, "T", "anotação pessoal");

        assertThat(criarIssue(tarefa, Map.of("corpo", "")).getStatusCode()).isEqualTo(CREATED);

        assertThat(corposCriados).containsExactly("{\"title\":\"T\"}");
        assertThat(jdbc.queryForObject("SELECT descricao FROM tarefa WHERE id = ?", String.class, tarefa))
                .isEqualTo("anotação pessoal");
    }

    // ---------- erros ----------

    @Test
    void tarefaDeOutroUsuarioDeveDar404SemChamarOGithub() {
        conectar();
        UUID projeto = projetoComRepo(10L);
        UUID tarefa = criarTarefa(projeto, "T", "");
        String outro = cadastrarELogar("outro-" + UUID.randomUUID() + "@email.com");
        GITHUB.expect(never(), requestTo(API + "/repos/" + repo + "/issues"));

        ResponseEntity<Map> response = chamar(HttpMethod.POST, "/tarefas/" + tarefa + "/github-issue", outro, null);

        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(response.getBody()).containsEntry("title", "Tarefa não encontrada");
        GITHUB.verify();
    }

    @Test
    void tarefaJaVinculadaDeveDar409() {
        conectar();
        UUID projeto = projetoComRepo(10L);
        UUID tarefa = criarTarefa(projeto, "T", "");
        jdbc.update("""
                UPDATE tarefa
                   SET github_repo = ?, github_issue_numero = 12, github_issue_url = ?, github_issue_id = 9012
                 WHERE id = ?
                """, repo, "https://github.com/" + repo + "/issues/12", tarefa);

        ResponseEntity<Map> response = criarIssue(tarefa, null);

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Tarefa já ligada a uma issue");
        assertThat(jdbc.queryForObject("SELECT github_issue_numero FROM tarefa WHERE id = ?", Integer.class, tarefa)).isEqualTo(12);
    }

    @Test
    void projetoSemRepoDeveDar422() {
        conectar();
        UUID projeto = projetoComRepo(null);
        UUID tarefa = criarTarefa(projeto, "T", "");

        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/tarefas/" + tarefa + "/github-issue/previa", token, null);

        assertThat(response.getStatusCode()).isEqualTo(UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).containsEntry("title", "Projeto sem repositório do GitHub");
    }

    @Test
    void tituloEmBrancoOuLongoDeveDar400() {
        conectar();
        UUID projeto = projetoComRepo(10L);
        UUID tarefa = criarTarefa(projeto, "T", "");

        ResponseEntity<Map> branco = criarIssue(tarefa, Map.of("titulo", "   "));
        ResponseEntity<Map> longo = criarIssue(tarefa, Map.of("titulo", "x".repeat(257)));

        assertThat(branco.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(branco.getBody()).containsEntry("title", "Dados inválidos");
        assertThat((List<Map<String, String>>) branco.getBody().get("errors")).extracting(e -> e.get("property")).contains("titulo");
        assertThat(longo.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(corposCriados).isEmpty();
    }

    @Test
    void permissaoAusenteDeveDar502SemAlterarATarefa() {
        long installation = conectar();
        UUID projeto = projetoComRepo(10L);
        esperarGithub(installation, 10, false, HttpStatus.FORBIDDEN);
        UUID tarefa = criarTarefa(projeto, "T", "");

        ResponseEntity<Map> response = criarIssue(tarefa, null);

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "Permissão do GitHub ausente");
        assertThat(jdbc.queryForObject("SELECT github_repo FROM tarefa WHERE id = ?", String.class, tarefa)).isNull();
    }

    // ---------- apoio ----------

    private HttpStatus aguardarECriar(CountDownLatch largada, UUID tarefa) {
        try {
            largada.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return HttpStatus.valueOf(criarIssue(tarefa, null).getStatusCode().value());
    }

    /** Token, busca do repo, criação (números sequenciais a partir de 42, ou o status de erro dado) e fechamento. */
    private void esperarGithub(long installation, long repoId, boolean privado, HttpStatus criacao) {
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"ghs_t\",\"expires_at\":\"2999-01-01T00:00:00Z\"}", MediaType.APPLICATION_JSON));
        GITHUB.expect(manyTimes(), requestTo(API + "/repos/" + repo))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":" + repoId + ",\"full_name\":\"" + repo + "\",\"private\":" + privado + "}",
                        MediaType.APPLICATION_JSON));
        if (criacao == HttpStatus.CREATED) {
            GITHUB.expect(manyTimes(), requestTo(API + "/repos/" + repo + "/issues"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(request -> {
                        corposCriados.add(((MockClientHttpRequest) request).getBodyAsString(StandardCharsets.UTF_8));
                        int numero = proximoNumero.getAndIncrement();
                        MockClientHttpResponse response = new MockClientHttpResponse(
                                ("{\"id\":" + (90_000 + numero) + ",\"number\":" + numero
                                        + ",\"html_url\":\"https://github.com/" + repo + "/issues/" + numero + "\"}")
                                        .getBytes(StandardCharsets.UTF_8), HttpStatus.CREATED);
                        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                        return response;
                    });
        } else {
            GITHUB.expect(manyTimes(), requestTo(API + "/repos/" + repo + "/issues"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withStatus(criacao));
        }
        for (int n = 42; n <= 43; n++) {
            String numero = String.valueOf(n);
            GITHUB.expect(manyTimes(), requestTo(API + "/repos/" + repo + "/issues/" + n))
                    .andExpect(method(HttpMethod.PATCH))
                    .andRespond(request -> {
                        fechadas.add(numero);
                        return withSuccess("{}", MediaType.APPLICATION_JSON).createResponse(request);
                    });
        }
    }

    private long conectar() {
        long installation = 1 + Math.abs(UUID.randomUUID().getMostSignificantBits() % 2_000_000_000L);
        jdbc.update("INSERT INTO github_instalacao (id, usuario_id, installation_id, conta, created_at) VALUES (?, ?, ?, 'dono', now())",
                UUID.randomUUID(), usuario, installation);
        return installation;
    }

    private UUID projetoComRepo(Long repoId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at, github_repo_id, github_repo)
                VALUES (?, ?, 'P', 'ATIVO', now(), now(), ?, ?)
                """, id, usuario, repoId, repoId == null ? null : repo);
        return id;
    }

    private UUID criarTarefa(UUID projeto, String titulo, String descricao) {
        ResponseEntity<Map> response = chamar(HttpMethod.POST, "/tarefas", token,
                Map.of("titulo", titulo, "descricao", descricao, "duracaoMinutos", 30, "projetoId", projeto));
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private ResponseEntity<Map> criarIssue(UUID tarefa, Map<String, Object> corpo) {
        return chamar(HttpMethod.POST, "/tarefas/" + tarefa + "/github-issue", token, corpo);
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
