package com.controlerotina.marco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.METHOD_NOT_ALLOWED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Instant;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** GET /historico/semanas-cumpridas, que também prova a consulta de minutos planejados e concluídos. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class HistoricoSemanasCumpridasIT {

    private static final String URL = "/historico/semanas-cumpridas";
    private static final String SENHA = "Senha@123";
    /** Terça 29/12/2026, 09:00 BRT. */
    private static final Instant AGORA = Instant.parse("2026-12-29T12:00:00Z");
    /** Segunda da última semana encerrada. */
    private static final LocalDate ULTIMA = LocalDate.of(2026, 12, 21);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        RelogioTeste relogio() {
            return new RelogioTeste(AGORA);
        }
    }

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired RelogioTeste relogio;

    private MarcoCenario cenario;
    private String email;
    private String token;
    private UUID usuario;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        cenario = new MarcoCenario(jdbc);
        entrar();
    }

    // ---------- janela e total ----------

    @Test
    void contaComDuasSemanasDeveTrazer26ItensSoComOsDoisUltimosCumpridos() {
        cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(1));
        cenario.semanaCumprida(usuario, ULTIMA);

        Map<String, Object> corpo = consultar();

        assertThat(corpo.get("total")).isEqualTo(2);
        assertThat(semanas(corpo)).hasSize(26);
        assertThat(semanas(corpo)).extracting(s -> s.get("inicio"))
                .startsWith("2026-06-29").endsWith("2026-12-14", "2026-12-21");
        assertThat(semanas(corpo).subList(0, 24)).extracting(s -> s.get("cumprida")).containsOnly(false);
        assertThat(semanas(corpo).subList(24, 26)).extracting(s -> s.get("cumprida")).containsOnly(true);
    }

    @Test
    void totalDeveIncluirAsSemanasForaDaJanela() {
        for (int i = 0; i < 30; i++) {
            cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(i));
        }

        Map<String, Object> corpo = consultar();

        assertThat(corpo.get("total")).isEqualTo(30);
        assertThat(semanas(corpo)).hasSize(26);
        assertThat(semanas(corpo)).extracting(s -> s.get("cumprida")).containsOnly(true);
    }

    @Test
    void contaNovaDeveTrazerTotalZeroE26SemanasNaoCumpridas() {
        Map<String, Object> corpo = consultar();

        assertThat(corpo.get("total")).isEqualTo(0);
        assertThat(semanas(corpo)).hasSize(26);
        assertThat(semanas(corpo)).extracting(s -> s.get("cumprida")).containsOnly(false);
    }

    @Test
    void semanaSoDeveAparecerDepoisDaMeiaNoiteDeDomingoEmBrt() {
        cenario.semanaCumprida(usuario, ULTIMA);

        relogio.agora = Instant.parse("2026-12-28T02:30:00Z"); // domingo 27/12, 23:30 BRT
        token = login();
        Map<String, Object> domingo = consultar();
        assertThat(domingo.get("total")).isEqualTo(0);
        assertThat(semanas(domingo).getLast()).containsEntry("inicio", "2026-12-14").containsEntry("cumprida", false);

        relogio.agora = Instant.parse("2026-12-28T03:00:00Z"); // segunda 28/12, 00:00 BRT
        token = login();
        Map<String, Object> segunda = consultar();
        assertThat(segunda.get("total")).isEqualTo(1);
        assertThat(semanas(segunda).getLast()).containsEntry("inicio", "2026-12-21").containsEntry("cumprida", true);
    }

    @Test
    void naoDeveContarSemanaDeOutroUsuario() {
        cenario.semanaCumprida(cenario.usuario(), ULTIMA);

        assertThat(consultar().get("total")).isEqualTo(0);
    }

    // ---------- minutos do plano aprovado vigente ----------

    @Test
    void deveCumprirCom240De300ENaoCom239() {
        cenario.diaAprovado(usuario, ULTIMA, 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(1), 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(2), 40, 60);
        LocalDate anterior = ULTIMA.minusWeeks(1);
        cenario.diaAprovado(usuario, anterior, 100, 0);
        cenario.diaAprovado(usuario, anterior.plusDays(1), 100, 0);
        cenario.diaAprovado(usuario, anterior.plusDays(2), 39, 61);

        assertThat(cumpridas()).containsExactly(ULTIMA.toString());
    }

    @Test
    void naoDeveCumprirComSoDoisDiasDePlanoAprovado() {
        cenario.diaAprovado(usuario, ULTIMA, 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(1), 100, 0);

        assertThat(cumpridas()).isEmpty();
    }

    @Test
    void diaComPlanoAprovadoSemBlocosNaoDeveContarParaOsTresDias() {
        cenario.diaAprovado(usuario, ULTIMA, 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(1), 100, 0);
        cenario.plano(usuario, ULTIMA.plusDays(2), 1, "APROVADO");

        assertThat(cumpridas()).isEmpty();
    }

    @Test
    void diaReplanejadoDeveUsarSoOsMinutosPlanejadosDaMaiorVersao() {
        // v1 ficou com 260 pendentes; o bloco concluído foi copiado para a v2, que está toda concluída.
        cenario.planoComBlocos(usuario, ULTIMA, 1, "APROVADO", 0, 260);
        cenario.planoComBlocos(usuario, ULTIMA, 2, "APROVADO", 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(1), 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(2), 100, 0);

        assertThat(cumpridas()).containsExactly(ULTIMA.toString());
    }

    @Test
    void diaReplanejadoNaoDeveSomarMinutosConcluidosDaVersaoAntiga() {
        cenario.planoComBlocos(usuario, ULTIMA, 1, "APROVADO", 500, 0);
        cenario.planoComBlocos(usuario, ULTIMA, 2, "APROVADO", 0, 100);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(1), 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(2), 100, 0);

        assertThat(cumpridas()).isEmpty();
    }

    @Test
    void rascunhoEDescartadoMaisNovosNaoDevemSubstituirOAprovado() {
        cenario.semanaCumprida(usuario, ULTIMA);
        cenario.planoComBlocos(usuario, ULTIMA, 2, "RASCUNHO", 0, 500);
        cenario.planoComBlocos(usuario, ULTIMA.plusDays(1), 2, "DESCARTADO", 0, 500);

        assertThat(cumpridas()).containsExactly(ULTIMA.toString());
    }

    @Test
    void semanaSoComItensAvulsosNaoDeveContar() {
        cenario.planoComBlocos(usuario, ULTIMA, 1, "TAREFA_AVULSA", 100, 0);
        cenario.planoComBlocos(usuario, ULTIMA.plusDays(1), 1, "HABITO_AVULSO", 100, 0);
        cenario.planoComBlocos(usuario, ULTIMA.plusDays(2), 1, "TAREFA_AVULSA", 100, 0);

        assertThat(cumpridas()).isEmpty();
    }

    @Test
    void avulsosConcluidosNaoDevemCompletarOs80PorCento() {
        for (int i = 0; i < 3; i++) {
            cenario.diaAprovado(usuario, ULTIMA.plusDays(i), 70, 30);
            cenario.planoComBlocos(usuario, ULTIMA.plusDays(i), 2, "TAREFA_AVULSA", 900, 0);
        }

        assertThat(cumpridas()).isEmpty();
    }

    @Test
    void execucaoAbortadaDeveContarSoComoPlanejada() {
        UUID plano = cenario.plano(usuario, ULTIMA, 1, "APROVADO");
        cenario.blocoDeTarefaNova(usuario, plano, 1, 100, "ABORTADO", ULTIMA);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(1), 100, 0);
        cenario.diaAprovado(usuario, ULTIMA.plusDays(2), 100, 0);

        assertThat(cumpridas()).isEmpty();
    }

    // ---------- erros ----------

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
    void deveRetornar405EmPost() {
        ResponseEntity<String> response = restTemplate.exchange(URL, HttpMethod.POST, comToken(token), String.class);

        assertThat(response.getStatusCode()).isEqualTo(METHOD_NOT_ALLOWED);
    }

    // ---------- apoio ----------

    private void entrar() {
        email = "semanas-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                Map.of("nome", "Ana", "email", email, "senha", SENHA), Map.class).getStatusCode()).isEqualTo(CREATED);
        token = login();
        usuario = jdbc.queryForObject("SELECT id FROM usuario WHERE email = ?", UUID.class, email);
    }

    /** O token vale 15 minutos no relógio do teste: mudou a hora, entra de novo. */
    private String login() {
        return restTemplate.postForEntity("/auth/login", Map.of("email", email, "senha", SENHA), Map.class)
                .getBody().get("accessToken").toString();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> consultar() {
        ResponseEntity<Map> response = restTemplate.exchange(URL, HttpMethod.GET, comToken(token), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(OK);
        return response.getBody();
    }

    /** Início das semanas cumpridas, conferindo que o total bate com a janela. */
    private List<Object> cumpridas() {
        Map<String, Object> corpo = consultar();
        List<Object> inicios = semanas(corpo).stream()
                .filter(s -> Boolean.TRUE.equals(s.get("cumprida"))).map(s -> s.get("inicio")).toList();
        assertThat(corpo.get("total")).isEqualTo(inicios.size());
        return inicios;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> semanas(Map<String, Object> corpo) {
        return (List<Map<String, Object>>) corpo.get("semanas");
    }

    private static HttpEntity<Void> comToken(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(headers);
    }
}
