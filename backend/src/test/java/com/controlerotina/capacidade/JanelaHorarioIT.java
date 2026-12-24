package com.controlerotina.capacidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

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

/** {@code GET}/{@code PUT /capacidades/janelas}. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class JanelaHorarioIT {

    private static final String SENHA = "Senha@123";
    private static final String ROTA = "/capacidades/janelas";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;
    @Autowired
    JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    void cadastrarELogar() {
        token = novaConta();
    }

    @Test
    void deveGravarELerOrdenadoPorDiaEInicio() {
        ResponseEntity<String> put = gravar(token, List.of(
                janela("TERCA", "08:00", "09:00"),
                janela("SEGUNDA", "19:00", "22:00"),
                janela("SEGUNDA", "07:00", "08:00")));

        assertThat(put.getStatusCode()).isEqualTo(OK);
        assertThat(ler(token)).containsExactly(
                janela("SEGUNDA", "07:00", "08:00"),
                janela("SEGUNDA", "19:00", "22:00"),
                janela("TERCA", "08:00", "09:00"));
    }

    @Test
    void usuarioSemJanelasDeveReceberListaVazia() {
        assertThat(ler(token)).isEmpty();
    }

    @Test
    void putDeveSubstituirEListaVaziaDeveApagarTudo() {
        gravar(token, List.of(janela("SEGUNDA", "07:00", "08:00")));
        gravar(token, List.of(janela("SEXTA", "20:00", "21:00")));
        assertThat(ler(token)).containsExactly(janela("SEXTA", "20:00", "21:00"));

        assertThat(gravar(token, List.of()).getStatusCode()).isEqualTo(OK);

        assertThat(ler(token)).isEmpty();
    }

    @Test
    void janelasEncostadasDe30MinutosESeisNoMesmoDiaDevemSerAceitas() {
        List<Map<String, String>> seis = List.of(
                janela("SEGUNDA", "06:00", "06:30"), janela("SEGUNDA", "06:30", "07:00"),
                janela("SEGUNDA", "07:00", "07:30"), janela("SEGUNDA", "07:30", "08:00"),
                janela("SEGUNDA", "08:00", "08:30"), janela("SEGUNDA", "08:30", "09:00"));

        assertThat(gravar(token, seis).getStatusCode()).isEqualTo(OK);

        assertThat(ler(token)).containsExactlyElementsOf(seis);
    }

    @Test
    void regraDeNegocioVioladaDeveDar400EManterAsAnteriores() {
        gravar(token, List.of(janela("SEGUNDA", "07:00", "08:00")));
        List<List<Map<String, String>>> invalidas = List.of(
                List.of(janela("SEGUNDA", "18:00", "20:00"), janela("SEGUNDA", "19:59", "21:00")),
                List.of(janela("SEGUNDA", "18:00", "20:00"), janela("SEGUNDA", "18:00", "20:00")),
                List.of(janela("SEGUNDA", "20:00", "20:00")),
                List.of(janela("SEGUNDA", "22:00", "19:00")),
                List.of(janela("SEGUNDA", "19:00", "19:29")),
                List.of(janela("SEGUNDA", "06:00", "06:30"), janela("SEGUNDA", "07:00", "07:30"),
                        janela("SEGUNDA", "08:00", "08:30"), janela("SEGUNDA", "09:00", "09:30"),
                        janela("SEGUNDA", "10:00", "10:30"), janela("SEGUNDA", "11:00", "11:30"),
                        janela("SEGUNDA", "12:00", "12:30")));

        for (List<Map<String, String>> corpo : invalidas) {
            ResponseEntity<String> r = gravar(token, corpo);

            assertThat(r.getStatusCode()).as(corpo.toString()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody()).as(corpo.toString()).contains("\"title\":\"Janela de horário inválida\"");
        }
        assertThat(ler(token)).containsExactly(janela("SEGUNDA", "07:00", "08:00"));
    }

    @Test
    void campoAusenteOuHoraMalformadaDeveDar400EManterAsAnteriores() {
        gravar(token, List.of(janela("SEGUNDA", "07:00", "08:00")));

        for (Map<String, String> invalida : List.of(
                Map.of("inicio", "19:00", "fim", "20:00"),
                Map.of("diaSemana", "SEGUNDA", "fim", "20:00"),
                Map.of("diaSemana", "SEGUNDA", "inicio", "19:00"),
                janela("SEGUNDA", "9h", "20:00"),
                janela("SEGUNDA", "19:00", "24:00"))) {
            ResponseEntity<String> r = gravar(token, List.of(invalida));

            assertThat(r.getStatusCode()).as(invalida.toString()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody()).as(invalida.toString()).contains("\"title\":");
        }
        assertThat(ler(token)).containsExactly(janela("SEGUNDA", "07:00", "08:00"));
    }

    @Test
    void outroUsuarioNaoDeveVerNemApagarAsMinhas() {
        gravar(token, List.of(janela("SEGUNDA", "07:00", "08:00")));
        String outro = novaConta();

        assertThat(ler(outro)).isEmpty();
        gravar(outro, List.of(janela("SEGUNDA", "07:30", "09:00")));
        gravar(outro, List.of());

        assertThat(ler(token)).containsExactly(janela("SEGUNDA", "07:00", "08:00"));
    }

    @Test
    void semSessaoDeveDar401SemAlterarNada() {
        gravar(token, List.of(janela("SEGUNDA", "07:00", "08:00")));

        for (HttpMethod metodo : List.of(HttpMethod.GET, HttpMethod.PUT)) {
            ResponseEntity<String> r = restTemplate.exchange(ROTA, metodo,
                    new HttpEntity<>(metodo == HttpMethod.PUT ? List.of() : null, headers(null)), String.class);

            assertThat(r.getStatusCode()).as(metodo.name()).isEqualTo(UNAUTHORIZED);
            assertThat(r.getBody()).contains("\"title\":\"Não autorizado\"");
        }
        assertThat(ler(token)).containsExactly(janela("SEGUNDA", "07:00", "08:00"));
    }

    @Test
    void putsConcorrentesNaoDevemSomarAsListas() {
        List<Map<String, String>> a = List.of(janela("SEGUNDA", "07:00", "09:00"));
        List<Map<String, String>> b = List.of(janela("SEGUNDA", "08:00", "10:00"));

        for (int i = 0; i < 5; i++) {
            CompletableFuture<ResponseEntity<String>> pa = CompletableFuture.supplyAsync(() -> gravar(token, a));
            CompletableFuture<ResponseEntity<String>> pb = CompletableFuture.supplyAsync(() -> gravar(token, b));

            assertThat(pa.join().getStatusCode()).isEqualTo(OK);
            assertThat(pb.join().getStatusCode()).isEqualTo(OK);
            assertThat(ler(token)).isIn(a, b);
        }
    }

    private static Map<String, String> janela(String dia, String inicio, String fim) {
        return Map.of("diaSemana", dia, "inicio", inicio, "fim", fim);
    }

    private ResponseEntity<String> gravar(String accessToken, List<Map<String, String>> janelas) {
        return restTemplate.exchange(ROTA, HttpMethod.PUT,
                new HttpEntity<>(janelas, headers(accessToken)), String.class);
    }

    private List<Map<String, String>> ler(String accessToken) {
        ResponseEntity<List> r = restTemplate.exchange(ROTA, HttpMethod.GET,
                new HttpEntity<>(headers(accessToken)), List.class);
        assertThat(r.getStatusCode()).isEqualTo(OK);
        return r.getBody();
    }

    private String novaConta() {
        String email = "janela-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return login.getBody().get("accessToken").toString();
    }

    private static HttpHeaders headers(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (accessToken != null) {
            headers.setBearerAuth(accessToken);
        }
        return headers;
    }
}
