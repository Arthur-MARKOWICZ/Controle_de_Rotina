package com.controlerotina.habito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.util.HashMap;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class HabitoLembreteIT {

    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private String accessToken;
    private UUID usuarioId;

    @BeforeEach
    void cadastrarELogar() {
        String email = "habito-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity(
                "/usuarios",
                json(Map.of("nome", "Dono Habito", "email", email, "senha", SENHA)),
                Map.class).getStatusCode()).isEqualTo(CREATED);

        ResponseEntity<Map> login = restTemplate.postForEntity(
                "/auth/login",
                json(Map.of("email", email, "senha", SENHA)),
                Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        accessToken = login.getBody().get("accessToken").toString();
        usuarioId = jdbcTemplate.queryForObject(
                "select id from usuario where email = ?",
                UUID.class,
                email);
    }

    @Test
    void deveCriarComHorarioELembretesEDevolverNoGetEDoDia() {
        UUID id = criar("07:00", List.of(10, 0));

        ResponseEntity<Map> get = restTemplate.exchange("/habitos/" + id, HttpMethod.GET, autenticado(), Map.class);
        assertThat(get.getBody().get("lembretesMinutosAntes")).isEqualTo(List.of(0, 10));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from habito_lembrete where habito_id = ?", Integer.class, id)).isEqualTo(2);

        ResponseEntity<String> doDia = restTemplate.exchange(
                "/habitos/do-dia?data=2026-12-07", HttpMethod.GET, autenticado(), String.class);
        assertThat(doDia.getStatusCode()).isEqualTo(OK);
        assertThat(doDia.getBody()).contains("\"lembretesMinutosAntes\":[0,10]");
    }

    @Test
    void deveManterLembretesQuandoPatchNaoEnviaOCampo() {
        UUID id = criar("07:00", List.of(5));

        ResponseEntity<Map> r = patch(id, Map.of("titulo", "Outro"), accessToken);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody().get("lembretesMinutosAntes")).isEqualTo(List.of(5));
    }

    @Test
    void deveRemoverLembretesQuandoPatchEnviaListaVazia() {
        UUID id = criar("07:00", List.of(5, 10));

        ResponseEntity<Map> r = patch(id, Map.of("lembretesMinutosAntes", List.of()), accessToken);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody().get("lembretesMinutosAntes")).isEqualTo(List.of());
        assertThat(contar(id)).isZero();
    }

    @Test
    void deveColapsarDuplicadosEmUmUnicoLembrete() {
        UUID id = criar("07:00", List.of(5, 5));

        assertThat(contar(id)).isEqualTo(1);
    }

    @Test
    void deveApagarLembretesAoLimparHorarioMesmoSemEnviarLista() {
        UUID id = criar("07:00", List.of(0, 5));
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("horarioPreferencial", null);

        ResponseEntity<Map> r = patch(id, corpo, accessToken);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody().get("lembretesMinutosAntes")).isEqualTo(List.of());
        assertThat(contar(id)).isZero();
    }

    @Test
    void deveRetornar404ESemAlterarQuandoHabitoEDeOutroUsuario() {
        UUID id = criar("07:00", List.of(5));
        String outro = cadastrarELogar("outro-" + UUID.randomUUID() + "@email.com");

        ResponseEntity<Map> r = patch(id, Map.of("lembretesMinutosAntes", List.of(10)), outro);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(contar(id)).isEqualTo(1);
    }

    @Test
    void deveRetornar400SemHorarioNaCriacao() {
        Map<String, Object> body = body(null, List.of(5));

        ResponseEntity<Map> r = restTemplate.exchange("/habitos", HttpMethod.POST, autenticadoJson(body), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody().get("title")).isEqualTo("Lembrete exige horário preferencial");
    }

    @Test
    void deveRetornar400QuandoPatchLimpaHorarioEEnviaLembretes() {
        UUID id = criar("07:00", List.of(5));
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("horarioPreferencial", null);
        corpo.put("lembretesMinutosAntes", List.of(5));

        ResponseEntity<Map> r = patch(id, corpo, accessToken);

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody().get("title")).isEqualTo("Lembrete exige horário preferencial");
        assertThat(contar(id)).isEqualTo(1);
    }

    @Test
    void deveRetornar400QuandoPatchEnviaLembretesEmHabitoSemHorario() {
        UUID id = criar(null, List.of());
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("lembretesMinutosAntes", List.of(5));

        ResponseEntity<Map> r = patch(id, corpo, accessToken);

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody().get("title")).isEqualTo("Lembrete exige horário preferencial");
        assertThat(contar(id)).isZero();
    }

    @Test
    void deveDevolverListaVaziaParaHabitoAnteriorAFuncionalidade() {
        UUID id = criar("07:00", List.of());
        jdbcTemplate.update("delete from habito_lembrete where habito_id = ?", id);

        ResponseEntity<Map> get = restTemplate.exchange("/habitos/" + id, HttpMethod.GET, autenticado(), Map.class);

        assertThat(get.getStatusCode()).isEqualTo(OK);
        assertThat(get.getBody().get("lembretesMinutosAntes")).isEqualTo(List.of());
    }

    @Test
    void deveRetornar400ParaAntecedenciaForaDoConjunto() {
        ResponseEntity<Map> r = restTemplate.exchange(
                "/habitos", HttpMethod.POST, autenticadoJson(body("07:00", List.of(15))), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody().get("title")).isEqualTo("Antecedência de lembrete inválida");
        assertThat(r.getBody().get("valor")).isEqualTo(15);
    }

    @Test
    void deveAceitarLembretesEmHabitoMetrica() {
        Map<String, Object> body = body("07:00", List.of(0));
        body.remove("duracaoMinutos");
        body.put("tipo", "METRICA");
        body.put("unidade", "copos");
        body.put("metaDiaria", 8);

        ResponseEntity<Map> r = restTemplate.exchange("/habitos", HttpMethod.POST, autenticadoJson(body), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        assertThat(r.getBody().get("lembretesMinutosAntes")).isEqualTo(List.of(0));
    }

    @Test
    void deveRejeitarValorForaDoConjuntoDiretoNoBanco() {
        UUID id = criar("07:00", List.of());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into habito_lembrete (habito_id, minutos_antes) values (?, 3)", id))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private Integer contar(UUID id) {
        return jdbcTemplate.queryForObject("select count(*) from habito_lembrete where habito_id = ?", Integer.class, id);
    }

    private UUID criar(String horario, List<Integer> lembretes) {
        ResponseEntity<Map> r = restTemplate.exchange(
                "/habitos", HttpMethod.POST, autenticadoJson(body(horario, lembretes)), Map.class);
        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(r.getBody().get("id").toString());
    }

    private static Map<String, Object> body(String horario, List<Integer> lembretes) {
        Map<String, Object> body = new HashMap<>();
        body.put("titulo", "Alongar");
        body.put("duracaoMinutos", 30);
        body.put("diasSemana", List.of("SEGUNDA"));
        body.put("horarioPreferencial", horario);
        body.put("lembretesMinutosAntes", lembretes);
        return body;
    }

    private ResponseEntity<Map> patch(UUID id, Map<String, Object> corpo, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return restTemplate.exchange("/habitos/" + id, HttpMethod.PATCH, new HttpEntity<>(corpo, headers), Map.class);
    }

    private String cadastrarELogar(String email) {
        restTemplate.postForEntity("/usuarios",
                json(Map.of("nome", "Outro", "email", email, "senha", SENHA)), Map.class);
        return restTemplate.postForEntity("/auth/login", json(Map.of("email", email, "senha", SENHA)), Map.class)
                .getBody().get("accessToken").toString();
    }

    private HttpEntity<Void> autenticado() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        return new HttpEntity<>(headers);
    }

    private HttpEntity<?> autenticadoJson(Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(accessToken);
        return new HttpEntity<>(body, headers);
    }

    private static HttpEntity<?> json(Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
