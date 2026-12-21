package com.controlerotina.integracao.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** API sem nenhuma variável {@code APP_GITHUB_*}: sobe normal e a integração fica indisponível. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class IntegracaoGithubIndisponivelIT {

    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;

    private String token;
    private UUID usuario;

    @BeforeEach
    void setUp() {
        String email = "gh-off-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        token = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class)
                .getBody().get("accessToken").toString();
        usuario = UUID.fromString(chamar(HttpMethod.GET, "/me", null).getBody().get("id").toString());
    }

    @Test
    void statusDeveDizerIndisponivel() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/integracoes/github", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("disponivel", false).containsEntry("conectado", false);
    }

    @Test
    void instalarDeveDar503() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/integracoes/github/instalar", null);

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("title", "Integração com GitHub indisponível");
    }

    @Test
    void gerenciarDeveDar503() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/integracoes/github/gerenciar", null);

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("title", "Integração com GitHub indisponível");
    }

    @Test
    void confirmarDeveDar503SemGravar() {
        ResponseEntity<Map> response = chamar(HttpMethod.POST, "/integracoes/github/instalacoes",
                Map.of("installationId", 123, "state", "qualquer"));

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("title", "Integração com GitHub indisponível");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM github_instalacao WHERE usuario_id = ?", Long.class, usuario))
                .isZero();
    }

    @Test
    void desconectarComVinculoAntigoDeveDar503EManterVinculo() {
        jdbc.update("INSERT INTO github_instalacao (id, usuario_id, installation_id, conta, created_at) VALUES (?, ?, ?, 'fulano', now())",
                UUID.randomUUID(), usuario, Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L) + 1);

        ResponseEntity<Map> response = chamar(HttpMethod.DELETE, "/integracoes/github", null);

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(chamar(HttpMethod.GET, "/integracoes/github", null).getBody())
                .containsEntry("disponivel", false).containsEntry("conectado", true).containsEntry("conta", "fulano");
    }

    @Test
    void excluirContaComVinculoNaoDeveChamarOGithub() {
        jdbc.update("INSERT INTO github_instalacao (id, usuario_id, installation_id, conta, created_at) VALUES (?, ?, ?, 'fulano', now())",
                UUID.randomUUID(), usuario, Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L) + 1);

        assertThat(chamar(HttpMethod.DELETE, "/me", Map.of("senhaAtual", SENHA)).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM github_instalacao WHERE usuario_id = ?", Long.class, usuario))
                .isZero();
    }

    @Test
    void listarRepositoriosDeveDar503() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/integracoes/github/repositorios", null);

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("title", "Integração com GitHub indisponível");
    }

    @Test
    void ligarRepoAoProjetoDeveDar503SemAlterarOProjeto() {
        UUID projeto = projetoComRepo(null, null);

        ResponseEntity<Map> response = chamar(HttpMethod.PATCH, "/projetos/" + projeto, Map.of("githubRepoId", 10));

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("title", "Integração com GitHub indisponível");
        assertThat(jdbc.queryForObject("SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projeto)).isNull();
    }

    @Test
    void desligarRepoDoProjetoDeveFuncionarComIntegracaoIndisponivel() {
        UUID projeto = projetoComRepo(10L, "dono/app");
        Map<String, Object> corpo = new java.util.HashMap<>();
        corpo.put("githubRepoId", null);

        ResponseEntity<Map> response = chamar(HttpMethod.PATCH, "/projetos/" + projeto, corpo);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("githubRepoId", null).containsEntry("githubRepo", null);
        assertThat(jdbc.queryForObject("SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projeto)).isNull();
    }

    @Test
    void previaDeIssueDeveDar503SemAlterarATarefa() {
        UUID projeto = projetoComRepo(10L, "dono/app");
        UUID tarefa = UUID.fromString(chamar(HttpMethod.POST, "/tarefas",
                Map.of("titulo", "T", "duracaoMinutos", 30, "projetoId", projeto)).getBody().get("id").toString());

        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/tarefas/" + tarefa + "/github-issue/previa", null);

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("title", "Integração com GitHub indisponível");
        assertThat(jdbc.queryForObject("SELECT github_repo FROM tarefa WHERE id = ?", String.class, tarefa)).isNull();
    }

    private UUID projetoComRepo(Long repoId, String repo) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at, github_repo_id, github_repo)
                VALUES (?, ?, 'P', 'ATIVO', now(), now(), ?, ?)
                """, id, usuario, repoId, repo);
        return id;
    }

    private ResponseEntity<Map> chamar(HttpMethod method, String path, Object corpo) {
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
