package com.controlerotina.integracao.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * API autenticada de sugestões GitHub: listar, aceitar e descartar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class GithubSugestaoIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-12-01T18:00:00Z");
    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LISTA =
            new ParameterizedTypeReference<>() {};

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void github(DynamicPropertyRegistry registry) {
        registry.add("app.github.app-id", () -> "4242");
        registry.add("app.github.slug", () -> "controle-rotina-teste");
        registry.add("app.github.private-key", ChavesGithubTeste::pemPkcs8);
        registry.add("app.github.api-url", () -> "https://api.github.test");
    }

    @TestConfiguration
    static class Config {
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

    @Autowired
    TestRestTemplate restTemplate;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    Relogio relogio;

    private String tokenA;
    private String tokenB;
    private UUID usuarioA;
    private UUID usuarioB;
    private UUID projetoP1;
    private UUID projetoP2;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        String emailA = "sug-a-" + UUID.randomUUID() + "@email.com";
        String emailB = "sug-b-" + UUID.randomUUID() + "@email.com";
        tokenA = cadastrarELogar(emailA);
        tokenB = cadastrarELogar(emailB);
        usuarioA = idPorEmail(emailA);
        usuarioB = idPorEmail(emailB);
        projetoP1 = projeto(usuarioA, "P1", 10L, "dono/app");
        projetoP2 = projeto(usuarioA, "P2", 20L, "dono/outro");
    }

    @Test
    void deveListarSomentePendentesDoUsuarioComProjetoNome() {
        UUID p1 = sugestao(usuarioA, projetoP1, "dono/app", 1, 101L, "PENDENTE");
        UUID p2 = sugestao(usuarioA, projetoP2, "dono/outro", 2, 102L, "PENDENTE");
        sugestao(usuarioA, projetoP1, "dono/app", 3, 103L, "ACEITA");
        sugestao(usuarioB, projeto(usuarioB, "B", 30L, "outro/b"), "outro/b", 1, 201L, "PENDENTE");

        ResponseEntity<List<Map<String, Object>>> resp = listar(tokenA, null);

        assertThat(resp.getStatusCode()).isEqualTo(OK);
        assertThat(resp.getBody()).extracting(m -> m.get("id").toString())
                .containsExactlyInAnyOrder(p1.toString(), p2.toString());
        assertThat(resp.getBody()).allMatch(m -> "PENDENTE".equals(m.get("status")));
        assertThat(item(resp.getBody(), p1)).containsEntry("projetoNome", "P1");
        assertThat(item(resp.getBody(), p2)).containsEntry("projetoNome", "P2");
    }

    @Test
    void deveFiltrarPendentesPorProjetoMantendoProjetoNome() {
        UUID p1 = sugestao(usuarioA, projetoP1, "dono/app", 1, 111L, "PENDENTE");
        sugestao(usuarioA, projetoP2, "dono/outro", 2, 112L, "PENDENTE");

        ResponseEntity<List<Map<String, Object>>> resp = listar(tokenA, projetoP1);

        assertThat(resp.getStatusCode()).isEqualTo(OK);
        assertThat(resp.getBody()).extracting(m -> m.get("id").toString())
                .containsExactly(p1.toString());
        assertThat(item(resp.getBody(), p1))
                .containsEntry("projetoId", projetoP1.toString())
                .containsEntry("projetoNome", "P1");
    }

    @Test
    void variasSugestoesNoMesmoProjetoDevemCompartilharProjetoNome() {
        UUID a = sugestao(usuarioA, projetoP1, "dono/app", 1, 211L, "PENDENTE");
        UUID b = sugestao(usuarioA, projetoP1, "dono/app", 2, 212L, "PENDENTE");

        ResponseEntity<List<Map<String, Object>>> resp = listar(tokenA, null);

        assertThat(resp.getStatusCode()).isEqualTo(OK);
        assertThat(resp.getBody()).extracting(m -> m.get("id").toString())
                .containsExactlyInAnyOrder(a.toString(), b.toString());
        assertThat(resp.getBody()).allMatch(m -> "P1".equals(m.get("projetoNome")));
    }

    @Test
    void projetoInacessivelNaListagemDeveUsarRotuloProjetoRemovido() {
        UUID projetoB = projeto(usuarioB, "B", 70L, "outro/z");
        UUID id = sugestao(usuarioA, projetoB, "outro/z", 1, 221L, "PENDENTE");

        ResponseEntity<List<Map<String, Object>>> resp = listar(tokenA, null);

        assertThat(resp.getStatusCode()).isEqualTo(OK);
        assertThat(item(resp.getBody(), id))
                .containsEntry("projetoId", projetoB.toString())
                .containsEntry("projetoNome", "(projeto removido)");
    }

    @Test
    void deveRetornarListaVaziaQuandoNaoHaPendentes() {
        sugestao(usuarioA, projetoP1, "dono/app", 1, 121L, "DESCARTADA");

        ResponseEntity<List<Map<String, Object>>> resp = listar(tokenA, null);

        assertThat(resp.getStatusCode()).isEqualTo(OK);
        assertThat(resp.getBody()).isEmpty();
    }

    @Test
    void listarSemAuthDeveRetornar401() {
        ResponseEntity<Map> resp = restTemplate.exchange(
                "/integracoes/github/sugestoes",
                HttpMethod.GET,
                new HttpEntity<>(headers(null)),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void projetoIdDeOutroUsuarioDeveRetornarListaVazia() {
        sugestao(usuarioA, projetoP1, "dono/app", 1, 131L, "PENDENTE");
        UUID projetoB = projeto(usuarioB, "B", 40L, "outro/repo");

        ResponseEntity<List<Map<String, Object>>> resp = listar(tokenA, projetoB);

        assertThat(resp.getStatusCode()).isEqualTo(OK);
        assertThat(resp.getBody()).isEmpty();
    }

    @Test
    void deveAceitarSemBodyComDefaults() {
        UUID id = sugestao(usuarioA, projetoP1, "dono/app", 42, 999L, "PENDENTE");

        ResponseEntity<Map> resp = aceitar(tokenA, id, null);

        assertThat(resp.getStatusCode()).isEqualTo(CREATED);
        assertThat(resp.getBody())
                .containsEntry("prioridade", "MEDIA")
                .containsEntry("duracaoMinutos", 30)
                .containsEntry("githubIssueId", 999)
                .containsEntry("githubIssueNumero", 42)
                .containsEntry("githubRepo", "dono/app")
                .containsEntry("projetoId", projetoP1.toString());
        assertThat(resp.getBody().get("prazo")).isNull();
        assertThat(statusSugestao(id)).isEqualTo("ACEITA");
        assertThat(contarTarefas(usuarioA)).isEqualTo(1);
    }

    @Test
    void deveAceitarComOverrideDeDuracaoEPrioridade() {
        UUID id = sugestao(usuarioA, projetoP1, "dono/app", 7, 777L, "PENDENTE");

        ResponseEntity<Map> resp = aceitar(tokenA, id, Map.of("duracaoMinutos", 45, "prioridade", "ALTA"));

        assertThat(resp.getStatusCode()).isEqualTo(CREATED);
        assertThat(resp.getBody())
                .containsEntry("duracaoMinutos", 45)
                .containsEntry("prioridade", "ALTA");
        assertThat(statusSugestao(id)).isEqualTo("ACEITA");
    }

    @Test
    void aceitarNaoDeveAlterarOutrasSugestoes() {
        UUID alvo = sugestao(usuarioA, projetoP1, "dono/app", 1, 141L, "PENDENTE");
        UUID outra = sugestao(usuarioA, projetoP2, "dono/outro", 2, 142L, "PENDENTE");

        assertThat(aceitar(tokenA, alvo, null).getStatusCode()).isEqualTo(CREATED);

        assertThat(statusSugestao(alvo)).isEqualTo("ACEITA");
        assertThat(statusSugestao(outra)).isEqualTo("PENDENTE");
    }

    @Test
    void aceitarSugestaoDeOutroUsuarioDeveRetornar404() {
        UUID idB = sugestao(usuarioB, projeto(usuarioB, "B", 50L, "outro/x"), "outro/x", 1, 151L, "PENDENTE");

        ResponseEntity<Map> resp = aceitar(tokenA, idB, null);

        assertThat(resp.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(resp.getBody().get("title")).isEqualTo("Sugestão GitHub não encontrada");
        assertThat(statusSugestao(idB)).isEqualTo("PENDENTE");
        assertThat(contarTarefas(usuarioB)).isZero();
    }

    @Test
    void aceitarJaProcessadaDeveRetornar409() {
        UUID aceita = sugestao(usuarioA, projetoP1, "dono/app", 1, 161L, "ACEITA");
        UUID descartada = sugestao(usuarioA, projetoP1, "dono/app", 2, 162L, "DESCARTADA");

        ResponseEntity<Map> r1 = aceitar(tokenA, aceita, null);
        ResponseEntity<Map> r2 = aceitar(tokenA, descartada, null);

        assertThat(r1.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r1.getBody().get("title")).isEqualTo("Sugestão GitHub já processada");
        assertThat(r2.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(contarTarefas(usuarioA)).isZero();
    }

    @Test
    void aceitarComProjetoSemRepoDeveRetornar409MantendoPendente() {
        UUID projetoSemRepo = projeto(usuarioA, "Sem", null, null);
        UUID id = sugestao(usuarioA, projetoSemRepo, "dono/app", 9, 171L, "PENDENTE");

        ResponseEntity<Map> resp = aceitar(tokenA, id, null);

        assertThat(resp.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(resp.getBody().get("title")).isEqualTo("Repositório não ligado");
        assertThat(statusSugestao(id)).isEqualTo("PENDENTE");
        assertThat(contarTarefas(usuarioA)).isZero();
    }

    @Test
    void deveDescartarPendenteSemCriarTarefa() {
        UUID id = sugestao(usuarioA, projetoP1, "dono/app", 1, 181L, "PENDENTE");

        ResponseEntity<Map> resp = descartar(tokenA, id);

        assertThat(resp.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(statusSugestao(id)).isEqualTo("DESCARTADA");
        assertThat(contarTarefas(usuarioA)).isZero();
    }

    @Test
    void descartarSugestaoDeOutroUsuarioDeveRetornar404() {
        UUID idB = sugestao(usuarioB, projeto(usuarioB, "B", 60L, "outro/y"), "outro/y", 1, 191L, "PENDENTE");

        ResponseEntity<Map> resp = descartar(tokenA, idB);

        assertThat(resp.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(resp.getBody().get("title")).isEqualTo("Sugestão GitHub não encontrada");
        assertThat(statusSugestao(idB)).isEqualTo("PENDENTE");
    }

    @Test
    void descartarJaProcessadaDeveRetornar409() {
        UUID id = sugestao(usuarioA, projetoP1, "dono/app", 1, 192L, "DESCARTADA");

        ResponseEntity<Map> resp = descartar(tokenA, id);

        assertThat(resp.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(resp.getBody().get("title")).isEqualTo("Sugestão GitHub já processada");
    }

    private ResponseEntity<List<Map<String, Object>>> listar(String token, UUID projetoId) {
        String url = projetoId == null
                ? "/integracoes/github/sugestoes"
                : "/integracoes/github/sugestoes?projetoId=" + projetoId;
        return restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers(token)), LISTA);
    }

    private ResponseEntity<Map> aceitar(String token, UUID id, Map<String, ?> body) {
        HttpHeaders h = headers(token);
        if (body != null) {
            h.setContentType(MediaType.APPLICATION_JSON);
        }
        return restTemplate.exchange(
                "/integracoes/github/sugestoes/" + id + "/aceitar",
                HttpMethod.POST,
                new HttpEntity<>(body, h),
                Map.class);
    }

    private ResponseEntity<Map> descartar(String token, UUID id) {
        return restTemplate.exchange(
                "/integracoes/github/sugestoes/" + id + "/descartar",
                HttpMethod.POST,
                new HttpEntity<>(headers(token)),
                Map.class);
    }

    private static HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity(
                "/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)),
                Map.class).getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity(
                "/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)),
                Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return login.getBody().get("accessToken").toString();
    }

    private UUID idPorEmail(String email) {
        return jdbc.queryForObject("SELECT id FROM usuario WHERE email = ?", UUID.class, email);
    }

    private UUID projeto(UUID usuarioId, String nome, Long repoId, String repo) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("""
                INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at, github_repo_id, github_repo)
                VALUES (?, ?, ?, 'ATIVO', ?, ?, ?, ?)
                """, id, usuarioId, nome, ts, ts, repoId, repo);
        return id;
    }

    private UUID sugestao(
            UUID usuarioId, UUID projeto, String repo, int numero, long issueId, String status
    ) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("""
                INSERT INTO github_sugestao
                  (id, usuario_id, projeto_id, github_repo, github_issue_numero, github_issue_id,
                   titulo, corpo, url, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'Titulo', 'Corpo', ?, ?, ?, ?)
                """,
                id,
                usuarioId,
                projeto,
                repo,
                numero,
                issueId,
                "https://github.com/" + repo + "/issues/" + numero,
                status,
                ts,
                ts);
        return id;
    }

    private String statusSugestao(UUID id) {
        return jdbc.queryForObject("SELECT status FROM github_sugestao WHERE id = ?", String.class, id);
    }

    private long contarTarefas(UUID usuarioId) {
        return jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ?", Long.class, usuarioId);
    }

    private static Map<String, Object> item(List<Map<String, Object>> lista, UUID id) {
        return lista.stream()
                .filter(m -> id.toString().equals(m.get("id").toString()))
                .findFirst()
                .orElseThrow();
    }
}
