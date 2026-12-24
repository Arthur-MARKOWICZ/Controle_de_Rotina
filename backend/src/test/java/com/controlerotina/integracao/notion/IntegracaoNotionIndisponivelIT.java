package com.controlerotina.integracao.notion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CONFLICT;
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

/** API sem {@code APP_NOTION_TOKEN_ENCRYPTION_KEY}: sobe normal e a integração fica indisponível. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class IntegracaoNotionIndisponivelIT {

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
        String email = "n-off-" + UUID.randomUUID() + "@email.com";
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
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/integracoes/notion", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("disponivel", false).containsEntry("conectado", false);
    }

    @Test
    void conectarDeveDar503SemGravar() {
        ResponseEntity<Map> response = chamar(HttpMethod.PUT, "/integracoes/notion", Map.of("token", "ntn_x"));

        assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("title", "Integração com Notion indisponível");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notion_conexao WHERE usuario_id = ?",
                Long.class, usuario)).isZero();
    }

    @Test
    void basesSemConexaoDeveDar409() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/integracoes/notion/bases", null);

        assertThat(response.getStatusCode()).isIn(CONFLICT, SERVICE_UNAVAILABLE);
    }

    @Test
    void exportSemNotionDeveTrazerNull() {
        assertThat(chamar(HttpMethod.GET, "/me/export", null).getBody().get("notion")).isNull();
    }

    @Test
    void excluirContaNaoDeveFalharSemConfiguracao() {
        assertThat(chamar(HttpMethod.DELETE, "/me", Map.of("senhaAtual", SENHA)).getStatusCode())
                .isEqualTo(NO_CONTENT);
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
