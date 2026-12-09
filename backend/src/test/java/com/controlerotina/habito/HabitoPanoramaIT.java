package com.controlerotina.habito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.historico.PeriodoBRT;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class HabitoPanoramaIT {

    private static final String SENHA = "Senha@123";
    private static final LocalDate HOJE = LocalDate.now(PeriodoBRT.ZONE);
    private static final Instant CRIADO = Instant.now().minus(40, ChronoUnit.DAYS);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    HabitoRepository habitoRepository;

    private static final Set<DiaSemana> TODOS = EnumSet.allOf(DiaSemana.class);

    private String accessToken;
    private UUID usuarioId;

    @BeforeEach
    void cadastrarELogar() {
        usuarioId = null;
        accessToken = cadastrar("panorama-" + UUID.randomUUID() + "@email.com");
    }

    @Test
    void deveOrdenarPorRiscoParadoAtencaoEmDia() {
        Set<DiaSemana> doisDias = Set.of(DiaSemana.de(HOJE.minusDays(1)), DiaSemana.de(HOJE.minusDays(2)));
        UUID emDia = criarHabito("Em dia", doisDias, StatusHabito.ATIVO);
        for (int d : new int[] {1, 2, 8, 9}) {
            concluirDireto(emDia, HOJE.minusDays(d));
        }
        UUID atencao = criarHabito("Atenção", doisDias, StatusHabito.ATIVO);
        concluirDireto(atencao, HOJE.minusDays(1));
        UUID parado = criarHabito("Parado", TODOS, StatusHabito.ATIVO);
        concluirDireto(parado, HOJE.minusDays(9));

        ResponseEntity<List> response = panorama();

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).extracting(i -> ((Map<?, ?>) i).get("classificacao"))
                .containsExactly("PARADO", "ATENCAO", "EM_DIA");
        Map<?, ?> itemParado = (Map<?, ?>) response.getBody().get(0);
        assertThat(itemParado.get("id")).isEqualTo(parado.toString());
        assertThat(itemParado.get("diasSemCumprimento")).isEqualTo(9);
        assertThat(((Map<?, ?>) response.getBody().get(2)).get("aderencia14d")).isEqualTo(100);
    }

    @Test
    void deveRetornarListaVaziaSemHabitosAtivos() {
        ResponseEntity<List> response = panorama();

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).isEmpty();
    }

    @Test
    void naoDeveListarHabitoPausadoNemExcluido() {
        criarHabito("Pausado", TODOS, StatusHabito.PAUSADO);
        UUID excluido = criarHabito("Excluído", TODOS, StatusHabito.ATIVO);
        assertThat(restTemplate.exchange("/habitos/" + excluido, HttpMethod.DELETE, authed(null), Void.class)
                .getStatusCode()).isEqualTo(NO_CONTENT);
        UUID ativo = criarHabito("Ativo", TODOS, StatusHabito.ATIVO);

        ResponseEntity<List> response = panorama();

        assertThat(response.getBody()).extracting(i -> ((Map<?, ?>) i).get("id")).containsExactly(ativo.toString());
    }

    @Test
    void naoDeveListarHabitoDeOutroUsuario() {
        criarHabito("Meu", TODOS, StatusHabito.ATIVO);
        accessToken = cadastrar("panorama-outro-" + UUID.randomUUID() + "@email.com");

        assertThat(panorama().getBody()).isEmpty();
    }

    @Test
    void deveRetornar401SemToken() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/habitos/panorama", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody().get("title")).isEqualTo("Não autorizado");
    }

    @Test
    void deveRetornar401ComTokenInvalido() {
        accessToken = "token-invalido";

        ResponseEntity<Map> response = restTemplate.exchange(
                "/habitos/panorama", HttpMethod.GET, authed(null), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody().get("title")).isEqualTo("Não autorizado");
    }

    private ResponseEntity<List> panorama() {
        return restTemplate.exchange("/habitos/panorama", HttpMethod.GET, authed(null), List.class);
    }

    private void concluirDireto(UUID habitoId, LocalDate data) {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/habitos/" + habitoId + "/concluir-direto?data=" + data,
                HttpMethod.POST, authed(Map.of("minutos", 30)), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(OK);
    }

    private UUID criarHabito(String titulo, Set<DiaSemana> dias, StatusHabito status) {
        return habitoRepository.save(new Habito(
                UUID.randomUUID(), usuarioId, titulo, null, 30, dias, null, status, 0, 0, CRIADO, CRIADO)).getId();
    }

    private String cadastrar(String email) {
        assertThat(restTemplate.postForEntity(
                "/usuarios", json(Map.of("nome", "Dono", "email", email, "senha", SENHA)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        String token = restTemplate.postForEntity(
                "/auth/login", json(Map.of("email", email, "senha", SENHA)), Map.class)
                .getBody().get("accessToken").toString();
        if (usuarioId == null) {
            usuarioId = jdbcTemplate.queryForObject("select id from usuario where email = ?", UUID.class, email);
        }
        return token;
    }

    private HttpEntity<?> authed(Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return body == null ? new HttpEntity<>(headers) : new HttpEntity<>(body, headers);
    }

    private static HttpEntity<Map<String, Object>> json(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(new HashMap<>(body), headers);
    }
}
