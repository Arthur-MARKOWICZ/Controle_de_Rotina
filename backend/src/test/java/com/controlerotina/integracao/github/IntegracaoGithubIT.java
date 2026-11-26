package com.controlerotina.integracao.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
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

/** Conexão com o GitHub App ponta a ponta, com o GitHub simulado por {@link MockRestServiceServer}. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class IntegracaoGithubIT {

    private static final String SENHA = "Senha@123";
    private static final String API = "https://api.github.test";
    private static final Instant AGORA = Instant.parse("2026-11-26T02:59:00Z");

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

        @Bean
        @Primary
        Relogio relogio() {
            return new Relogio();
        }
    }

    static class Relogio extends Clock {
        volatile Instant agora = AGORA;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(agora, zone);
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired Relogio relogio;

    private String tokenA;
    private UUID usuarioA;
    private String emailA;
    private String tokenB;
    private UUID usuarioB;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        GITHUB.reset();
        emailA = "gh-a-" + UUID.randomUUID() + "@email.com";
        tokenA = cadastrarELogar(emailA);
        usuarioA = idDe(tokenA);
        tokenB = cadastrarELogar("gh-b-" + UUID.randomUUID() + "@email.com");
        usuarioB = idDe(tokenB);
    }

    @AfterEach
    void restaurar() {
        relogio.agora = AGORA;
    }

    // ---------- caminho feliz ----------

    @Test
    void deveConectarConsultarEDesconectar() {
        long installation = novaInstalacao();
        String url = chamar(HttpMethod.GET, "/integracoes/github/instalar", tokenA, null).getBody().get("url").toString();
        assertThat(url).startsWith("https://github.com/apps/controle-rotina-teste/installations/new?state=");

        esperarInstalacao(installation, "fulano");
        ResponseEntity<Map> confirmada = confirmar(tokenA, installation, stateDe(url));

        assertThat(confirmada.getStatusCode()).isEqualTo(OK);
        assertThat(confirmada.getBody()).containsEntry("conectado", true).containsEntry("conta", "fulano")
                .containsEntry("disponivel", true).containsEntry("conectadoEm", "2026-11-26T02:59:00Z");
        assertThat(chamar(HttpMethod.GET, "/integracoes/github", tokenA, null).getBody())
                .containsEntry("conectado", true).containsEntry("conta", "fulano")
                .doesNotContainKey("installationId");
        GITHUB.verify();
        GITHUB.reset();

        GITHUB.expect(requestTo(API + "/app/installations/" + installation))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        assertThat(chamar(HttpMethod.DELETE, "/integracoes/github", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(chamar(HttpMethod.GET, "/integracoes/github", tokenA, null).getBody())
                .containsEntry("conectado", false).containsEntry("conta", null).containsEntry("conectadoEm", null);
        assertThat(vinculos(usuarioA)).isZero();
        GITHUB.verify();
    }

    // ---------- anomalias ----------

    @Test
    void reconfirmarAMesmaInstalacaoDeveSerIdempotente() {
        long installation = novaInstalacao();
        conectar(tokenA, installation, "fulano");

        ResponseEntity<Map> deNovo = confirmar(tokenA, installation, state(tokenA));

        assertThat(deNovo.getStatusCode()).isEqualTo(OK);
        assertThat(deNovo.getBody()).containsEntry("conectado", true).containsEntry("conta", "fulano");
        assertThat(vinculos(usuarioA)).isEqualTo(1);
    }

    @Test
    void statusNaoDeveMostrarVinculoDeOutroUsuario() {
        conectar(tokenA, novaInstalacao(), "fulano");

        assertThat(chamar(HttpMethod.GET, "/integracoes/github", tokenB, null).getBody())
                .containsEntry("disponivel", true).containsEntry("conectado", false).containsEntry("conta", null);
    }

    @Test
    void desconectarInstalacaoJaRemovidaNoGithubDeveApagarVinculo() {
        long installation = novaInstalacao();
        conectar(tokenA, installation, "fulano");
        GITHUB.expect(requestTo(API + "/app/installations/" + installation))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(chamar(HttpMethod.DELETE, "/integracoes/github", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(vinculos(usuarioA)).isZero();
    }

    @Test
    void confirmacoesConcorrentesDaMesmaInstalacaoDevemGerarUmSoVinculo() throws Exception {
        long installation = novaInstalacao();
        GITHUB.expect(manyTimes(), requestTo(API + "/app/installations/" + installation))
                .andRespond(withSuccess(corpoInstalacao(installation, "fulano"), MediaType.APPLICATION_JSON));
        String stateA = state(tokenA);
        String stateB = state(tokenB);
        CountDownLatch largada = new CountDownLatch(1);

        CompletableFuture<HttpStatus> a = CompletableFuture.supplyAsync(() -> aguardarEConfirmar(largada, tokenA, installation, stateA));
        CompletableFuture<HttpStatus> b = CompletableFuture.supplyAsync(() -> aguardarEConfirmar(largada, tokenB, installation, stateB));
        largada.countDown();

        assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(OK, CONFLICT);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_instalacao WHERE installation_id = ?", Long.class, installation)).isEqualTo(1);
    }

    // ---------- erros ----------

    @Test
    void stateExpiradoDeveDar400SemChamarOGithub() {
        String state = state(tokenA);
        relogio.agora = AGORA.plus(Duration.ofMinutes(11));

        ResponseEntity<Map> response = confirmar(tokenA, novaInstalacao(), state);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "State inválido");
        assertThat(vinculos(usuarioA)).isZero();
        GITHUB.verify();
    }

    @Test
    void stateDeOutroUsuarioDeveDar400() {
        ResponseEntity<Map> response = confirmar(tokenB, novaInstalacao(), state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "State inválido");
        assertThat(vinculos(usuarioB)).isZero();
    }

    @Test
    void instalacaoDeOutroUsuarioDeveDar409() {
        long installation = novaInstalacao();
        conectar(tokenA, installation, "fulano");

        ResponseEntity<Map> response = confirmar(tokenB, installation, state(tokenB));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Instalação já conectada");
        assertThat(vinculos(usuarioB)).isZero();
        assertThat(contaDe(usuarioA)).isEqualTo("fulano");
    }

    @Test
    void usuarioJaConectadoAOutraInstalacaoDeveDar409() {
        long primeira = novaInstalacao();
        conectar(tokenA, primeira, "fulano");

        ResponseEntity<Map> response = confirmar(tokenA, novaInstalacao(), state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Conta GitHub já conectada");
        assertThat(jdbc.queryForObject(
                "SELECT installation_id FROM github_instalacao WHERE usuario_id = ?", Long.class, usuarioA)).isEqualTo(primeira);
    }

    @Test
    void instalacaoDesconhecidaDoGithubDeveDar400ComInstallationId() {
        long installation = novaInstalacao();
        GITHUB.expect(requestTo(API + "/app/installations/" + installation)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        ResponseEntity<Map> response = confirmar(tokenA, installation, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Instalação do GitHub não encontrada")
                .containsEntry("installationId", (int) installation);
        assertThat(vinculos(usuarioA)).isZero();
    }

    @Test
    void githubForaDoArNaConfirmacaoDeveDar502SemGravar() {
        long installation = novaInstalacao();
        GITHUB.expect(requestTo(API + "/app/installations/" + installation))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        ResponseEntity<Map> response = confirmar(tokenA, installation, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "GitHub indisponível");
        assertThat(vinculos(usuarioA)).isZero();
    }

    @Test
    void githubFalhandoAoDesinstalarDeveDar502EManterVinculo() {
        long installation = novaInstalacao();
        conectar(tokenA, installation, "fulano");
        GITHUB.expect(requestTo(API + "/app/installations/" + installation))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        ResponseEntity<Map> response = chamar(HttpMethod.DELETE, "/integracoes/github", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "GitHub indisponível");
        assertThat(vinculos(usuarioA)).isEqualTo(1);
    }

    @Test
    void desconectarSemConexaoDeveDar404SemChamarOGithub() {
        ResponseEntity<Map> response = chamar(HttpMethod.DELETE, "/integracoes/github", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(response.getBody()).containsEntry("title", "Conta GitHub não conectada");
        GITHUB.verify();
    }

    @Test
    void semTokenDeveDar401() {
        assertThat(chamar(HttpMethod.GET, "/integracoes/github/instalar", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.GET, "/integracoes/github", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void installationIdAusenteOuNaoPositivoDeveDar400() {
        String state = state(tokenA);
        Map<String, Object> semId = new HashMap<>();
        semId.put("state", state);

        assertThat(chamar(HttpMethod.POST, "/integracoes/github/instalacoes", tokenA, semId).getStatusCode())
                .isEqualTo(BAD_REQUEST);
        assertThat(confirmar(tokenA, 0, state).getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(chamar(HttpMethod.POST, "/integracoes/github/instalacoes", tokenA,
                Map.of("installationId", 5, "state", " ")).getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(vinculos(usuarioA)).isZero();
    }

    // ---------- LGPD ----------

    @Test
    void exportDeveTrazerAConexaoSemSegredos() {
        long installation = novaInstalacao();
        conectar(tokenA, installation, "fulano");
        conectar(tokenB, novaInstalacao(), "beltrano");

        ResponseEntity<String> bruto = restTemplate.exchange(
                "/me/export", HttpMethod.GET, new HttpEntity<>(headers(tokenA)), String.class);
        Map<String, Object> export = chamar(HttpMethod.GET, "/me/export", tokenA, null).getBody();

        assertThat((Map<String, Object>) export.get("githubInstalacao"))
                .containsEntry("installationId", (int) installation)
                .containsEntry("conta", "fulano")
                .containsEntry("conectadoEm", "2026-11-26T02:59:00Z");
        assertThat(bruto.getBody()).doesNotContain("beltrano").doesNotContain("PRIVATE KEY").doesNotContain("\"state\"");
    }

    @Test
    void exportSemConexaoDeveTrazerNull() {
        Map<String, Object> export = chamar(HttpMethod.GET, "/me/export", tokenA, null).getBody();

        assertThat(export).containsKey("githubInstalacao");
        assertThat(export.get("githubInstalacao")).isNull();
    }

    @Test
    void excluirContaDeveDesinstalarOAppDepoisDeApagar() {
        long installation = novaInstalacao();
        conectar(tokenA, installation, "fulano");
        GITHUB.expect(requestTo(API + "/app/installations/" + installation))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(request -> assertThat(vinculos(usuarioA)).isZero())
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarUsuario(usuarioA)).isZero();
        GITHUB.verify();
    }

    @Test
    void githubForaDoArNaoDeveImpedirExclusaoDeConta() {
        long installation = novaInstalacao();
        conectar(tokenA, installation, "fulano");
        GITHUB.expect(requestTo(API + "/app/installations/" + installation))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarUsuario(usuarioA)).isZero();
        assertThat(vinculos(usuarioA)).isZero();
    }

    @Test
    void excluirContaSemConexaoNaoDeveChamarOGithub() {
        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarUsuario(usuarioA)).isZero();
        GITHUB.verify();
    }

    @Test
    void excluirContaComSenhaErradaNaoDeveApagarNemDesinstalar() {
        conectar(tokenA, novaInstalacao(), "fulano");

        assertThat(excluirConta(tokenA, "Errada@123").getStatusCode()).isEqualTo(UNAUTHORIZED);

        assertThat(contarUsuario(usuarioA)).isEqualTo(1);
        assertThat(vinculos(usuarioA)).isEqualTo(1);
        GITHUB.verify();
    }

    // ---------- apoio ----------

    private void conectar(String token, long installation, String conta) {
        esperarInstalacao(installation, conta);
        assertThat(confirmar(token, installation, state(token)).getStatusCode()).isEqualTo(OK);
        GITHUB.verify();
        GITHUB.reset();
    }

    private void esperarInstalacao(long installation, String conta) {
        GITHUB.expect(requestTo(API + "/app/installations/" + installation))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(corpoInstalacao(installation, conta), MediaType.APPLICATION_JSON));
    }

    private static String corpoInstalacao(long installation, String conta) {
        return "{\"id\":" + installation + ",\"account\":{\"login\":\"" + conta + "\",\"type\":\"User\"}}";
    }

    private HttpStatus aguardarEConfirmar(CountDownLatch largada, String token, long installation, String state) {
        try {
            largada.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return HttpStatus.valueOf(confirmar(token, installation, state).getStatusCode().value());
    }

    private String state(String token) {
        return stateDe(chamar(HttpMethod.GET, "/integracoes/github/instalar", token, null).getBody().get("url").toString());
    }

    private static String stateDe(String url) {
        String query = URI.create(url).getRawQuery();
        return URLDecoder.decode(query.substring("state=".length()), StandardCharsets.UTF_8);
    }

    private ResponseEntity<Map> confirmar(String token, long installation, String state) {
        return chamar(HttpMethod.POST, "/integracoes/github/instalacoes", token,
                Map.of("installationId", installation, "state", state));
    }

    private ResponseEntity<Map> excluirConta(String token, String senha) {
        return chamar(HttpMethod.DELETE, "/me", token, Map.of("senhaAtual", senha));
    }

    private static long novaInstalacao() {
        return 1 + Math.abs(UUID.randomUUID().getMostSignificantBits() % 2_000_000_000L);
    }

    private long vinculos(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM github_instalacao WHERE usuario_id = ?", Long.class, usuario);
    }

    private String contaDe(UUID usuario) {
        return jdbc.queryForObject("SELECT conta FROM github_instalacao WHERE usuario_id = ?", String.class, usuario);
    }

    private long contarUsuario(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM usuario WHERE id = ?", Long.class, usuario);
    }

    private UUID idDe(String token) {
        return UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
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
