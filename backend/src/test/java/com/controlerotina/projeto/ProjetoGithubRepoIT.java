package com.controlerotina.projeto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.github.ChavesGithubTeste;

/** Ligar, trocar e desligar o repo do projeto via {@code PATCH /projetos/{id}}, com o GitHub simulado. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class ProjetoGithubRepoIT {

    private static final String SENHA = "Senha@123";
    private static final String API = "https://api.github.test";
    private static final String REPOS = "{\"total_count\":2,\"repositories\":["
            + "{\"id\":10,\"full_name\":\"Dono/App\",\"private\":true},"
            + "{\"id\":11,\"full_name\":\"dono/site\",\"private\":false}]}";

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

    @BeforeEach
    void setUp() {
        GITHUB.reset();
        token = cadastrarELogar("repo-" + UUID.randomUUID() + "@email.com");
        usuario = UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
    }

    // ---------- caminho feliz ----------

    @Test
    void deveLigarRepoEExporNoGetENaListagem() {
        long installation = conectar(usuario);
        esperarRepos(installation, REPOS);
        UUID projeto = criarProjeto(token, "Site");

        ResponseEntity<Map> response = patch(token, projeto, Map.of("githubRepoId", 10));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("githubRepoId", 10).containsEntry("githubRepo", "dono/app");
        assertThat(chamar(HttpMethod.GET, "/projetos/" + projeto, token, null).getBody())
                .containsEntry("githubRepoId", 10).containsEntry("githubRepo", "dono/app");
        List<Map<String, Object>> conteudo = (List<Map<String, Object>>) chamar(HttpMethod.GET, "/projetos", token, null)
                .getBody().get("content");
        assertThat(conteudo).anySatisfy(p -> assertThat(p)
                .containsEntry("id", projeto.toString()).containsEntry("githubRepo", "dono/app"));
    }

    // ---------- anomalias ----------

    @Test
    void trocarDeRepoDeveLiberarOAnterior() {
        long installation = conectar(usuario);
        esperarRepos(installation, REPOS);
        UUID a = criarProjeto(token, "A");
        UUID b = criarProjeto(token, "B");
        assertThat(patch(token, a, Map.of("githubRepoId", 10)).getStatusCode()).isEqualTo(OK);

        assertThat(patch(token, a, Map.of("githubRepoId", 11)).getBody()).containsEntry("githubRepo", "dono/site");

        assertThat(patch(token, b, Map.of("githubRepoId", 10)).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void desligarDeveDeixarCamposNulos() {
        long installation = conectar(usuario);
        esperarRepos(installation, REPOS);
        UUID projeto = criarProjeto(token, "Site");
        patch(token, projeto, Map.of("githubRepoId", 10));
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("githubRepoId", null);

        ResponseEntity<Map> response = patch(token, projeto, corpo);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("githubRepoId", null).containsEntry("githubRepo", null);
    }

    @Test
    void ligacoesSimultaneasDoMesmoRepoDevemDeixarUmSoProjetoLigado() throws Exception {
        long installation = conectar(usuario);
        esperarRepos(installation, REPOS);
        UUID a = criarProjeto(token, "A");
        UUID b = criarProjeto(token, "B");
        CountDownLatch largada = new CountDownLatch(1);

        CompletableFuture<HttpStatus> ra = CompletableFuture.supplyAsync(() -> aguardarELigar(largada, a));
        CompletableFuture<HttpStatus> rb = CompletableFuture.supplyAsync(() -> aguardarELigar(largada, b));
        largada.countDown();

        assertThat(List.of(ra.get(), rb.get())).containsExactlyInAnyOrder(OK, CONFLICT);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM projeto WHERE usuario_id = ? AND github_repo_id = 10",
                Long.class, usuario)).isEqualTo(1);
    }

    // ---------- erros ----------

    @Test
    void repoForaDaInstalacaoDeveDar403SemMudarNome() {
        long installation = conectar(usuario);
        esperarRepos(installation, REPOS);
        UUID projeto = criarProjeto(token, "Antigo");

        ResponseEntity<Map> response = patch(token, projeto, Map.of("nome", "Novo", "githubRepoId", 99));

        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(response.getBody()).containsEntry("title", "Repositório fora da instalação")
                .containsEntry("githubRepoId", 99);
        assertThat(jdbc.queryForMap("SELECT nome, github_repo_id FROM projeto WHERE id = ?", projeto))
                .containsEntry("nome", "Antigo").containsEntry("github_repo_id", null);
    }

    @Test
    void repoLigadoAProjetoArquivadoDeveDar409ComProjetoId() {
        long installation = conectar(usuario);
        esperarRepos(installation, REPOS);
        UUID arquivado = criarProjeto(token, "Velho");
        patch(token, arquivado, Map.of("githubRepoId", 10));
        jdbc.update("UPDATE projeto SET status = 'ARQUIVADO' WHERE id = ?", arquivado);
        UUID novo = criarProjeto(token, "Novo");

        ResponseEntity<Map> response = patch(token, novo, Map.of("githubRepoId", 10));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Repositório já ligado a outro projeto")
                .containsEntry("projetoId", arquivado.toString());
        assertThat(jdbc.queryForObject("SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, novo)).isNull();
    }

    @Test
    void ligarSemContaConectadaDeveDar409() {
        UUID projeto = criarProjeto(token, "Site");

        ResponseEntity<Map> response = patch(token, projeto, Map.of("githubRepoId", 10));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "GitHub não conectado");
        assertThat(jdbc.queryForObject("SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projeto)).isNull();
        GITHUB.verify();
    }

    @Test
    void projetoDeOutroUsuarioDeveDar404SemChamarOGithub() {
        conectar(usuario);
        String outro = cadastrarELogar("repo-outro-" + UUID.randomUUID() + "@email.com");
        UUID alheio = criarProjeto(outro, "Dele");

        ResponseEntity<Map> response = patch(token, alheio, Map.of("githubRepoId", 10));

        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(response.getBody()).containsEntry("title", "Projeto não encontrado");
        GITHUB.verify();
    }

    @Test
    void githubForaDoArDeveDar502SemMudarProjeto() {
        long installation = conectar(usuario);
        GITHUB.expect(requestTo(API + "/app/installations/" + installation + "/access_tokens"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        UUID projeto = criarProjeto(token, "Antigo");

        ResponseEntity<Map> response = patch(token, projeto, Map.of("nome", "Novo", "githubRepoId", 10));

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "GitHub indisponível");
        assertThat(jdbc.queryForObject("SELECT nome FROM projeto WHERE id = ?", String.class, projeto)).isEqualTo("Antigo");
    }

    // ---------- apoio ----------

    private HttpStatus aguardarELigar(CountDownLatch largada, UUID projeto) {
        try {
            largada.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return HttpStatus.valueOf(patch(token, projeto, Map.of("githubRepoId", 10)).getStatusCode().value());
    }

    private long conectar(UUID usuario) {
        long installation = 1 + Math.abs(UUID.randomUUID().getMostSignificantBits() % 2_000_000_000L);
        jdbc.update("INSERT INTO github_instalacao (id, usuario_id, installation_id, conta, created_at) VALUES (?, ?, ?, 'fulano', now())",
                UUID.randomUUID(), usuario, installation);
        return installation;
    }

    private void esperarRepos(long installation, String corpo) {
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"ghs_t\",\"expires_at\":\"2999-01-01T00:00:00Z\"}",
                        MediaType.APPLICATION_JSON));
        GITHUB.expect(manyTimes(), requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andRespond(withSuccess(corpo, MediaType.APPLICATION_JSON));
    }

    private UUID criarProjeto(String token, String nome) {
        ResponseEntity<Map> response = chamar(HttpMethod.POST, "/projetos", token, Map.of("nome", nome));
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private ResponseEntity<Map> patch(String token, UUID projeto, Map<String, Object> corpo) {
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
