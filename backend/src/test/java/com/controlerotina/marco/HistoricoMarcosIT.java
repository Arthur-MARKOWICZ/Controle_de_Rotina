package com.controlerotina.marco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.METHOD_NOT_ALLOWED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.LocalDate;
import java.util.List;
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
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** GET /historico/marcos. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class HistoricoMarcosIT {

    private static final String URL = "/historico/marcos";
    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;

    private MarcoCenario cenario;
    private String token;
    private UUID usuario;

    @BeforeEach
    void cadastrarELogar() {
        cenario = new MarcoCenario(jdbc);
        String email = "marcos-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                Map.of("nome", "Ana", "email", email, "senha", SENHA), Map.class).getStatusCode()).isEqualTo(CREATED);
        token = restTemplate.postForEntity("/auth/login", Map.of("email", email, "senha", SENHA), Map.class)
                .getBody().get("accessToken").toString();
        usuario = jdbc.queryForObject("SELECT id FROM usuario WHERE email = ?", UUID.class, email);
    }

    @Test
    void deveListarDoMaisRecenteAoMaisAntigoComTodosOsCampos() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês B2");
        cenario.marcoHoras(usuario, objetivo, 50, LocalDate.of(2026, 12, 23));
        cenario.marcoSemanas(usuario, 12, LocalDate.of(2026, 12, 27));
        cenario.marcoSemanas(usuario, 1, LocalDate.of(2026, 8, 9));

        List<Map<String, Object>> marcos = listar();

        assertThat(marcos).extracting(m -> m.get("alcancadoEm"))
                .containsExactly("2026-12-27", "2026-12-23", "2026-08-09");
        assertThat(marcos.get(0)).containsEntry("tipo", "SEMANAS_CUMPRIDAS").containsEntry("limite", 12);
        assertThat(marcos.get(0).get("objetivoId")).isNull();
        assertThat(marcos.get(0).get("objetivoTitulo")).isNull();
        assertThat(marcos.get(1))
                .containsEntry("tipo", "HORAS_OBJETIVO")
                .containsEntry("limite", 50)
                .containsEntry("objetivoId", objetivo.toString())
                .containsEntry("objetivoTitulo", "Inglês B2");
    }

    @Test
    void deveDevolverListaVaziaQuandoNaoHaMarcos() {
        assertThat(listar()).isEmpty();
    }

    @Test
    void naoDeveListarMarcosDeOutroUsuario() {
        UUID outro = cenario.usuario();
        cenario.marcoSemanas(outro, 4, LocalDate.of(2026, 12, 27));
        cenario.marcoHoras(outro, cenario.objetivo(outro, "Alheio"), 10, LocalDate.of(2026, 12, 27));
        cenario.marcoSemanas(usuario, 1, LocalDate.of(2026, 12, 20));

        assertThat(listar()).extracting(m -> m.get("limite")).containsExactly(1);
        assertThat(cenario.marcos(outro)).hasSize(2);
    }

    @Test
    void deveMostrarOTituloAtualQuandoOObjetivoFoiRenomeado() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.marcoHoras(usuario, objetivo, 10, LocalDate.of(2026, 12, 23));
        jdbc.update("UPDATE objetivo SET titulo = 'Inglês avançado' WHERE id = ?", objetivo);

        assertThat(listar()).extracting(m -> m.get("objetivoTitulo")).containsExactly("Inglês avançado");
    }

    @Test
    void deveManterOsMarcosDeObjetivoArquivado() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.marcoHoras(usuario, objetivo, 10, LocalDate.of(2026, 12, 23));
        cenario.arquivar(objetivo);

        assertThat(listar()).extracting(m -> m.get("objetivoTitulo")).containsExactly("Inglês");
    }

    @Test
    void consultarNaoDeveConcederMarco() {
        // Semana já encerrada em qualquer data de execução do teste.
        cenario.semanaCumprida(usuario, LocalDate.of(2026, 1, 5));

        assertThat(listar()).isEmpty();
        assertThat(cenario.marcos(usuario)).isEmpty();
    }

    @Test
    void deveRetornar401SemToken() {
        ResponseEntity<Map> response = restTemplate.getForEntity(URL, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody().get("title")).isEqualTo("Não autorizado");
    }

    @Test
    void deveRetornar401ComTokenInvalido() {
        ResponseEntity<Map> response = restTemplate.exchange(URL, HttpMethod.GET, comToken(token + "x"), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody().get("title")).isEqualTo("Não autorizado");
    }

    @Test
    void deveRetornar405EmPostSemGravarMarco() {
        ResponseEntity<String> response = restTemplate.exchange(URL, HttpMethod.POST, comToken(token), String.class);

        assertThat(response.getStatusCode()).isEqualTo(METHOD_NOT_ALLOWED);
        assertThat(cenario.marcos(usuario)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listar() {
        ResponseEntity<List> response = restTemplate.exchange(URL, HttpMethod.GET, comToken(token), List.class);
        assertThat(response.getStatusCode()).isEqualTo(OK);
        return response.getBody();
    }

    private static HttpEntity<Void> comToken(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(headers);
    }
}
