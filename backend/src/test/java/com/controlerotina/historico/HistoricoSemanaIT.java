package com.controlerotina.historico;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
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

import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.xp.entity.TipoXpEvento;
import com.controlerotina.xp.entity.XpEvento;
import com.controlerotina.xp.repository.XpEventoRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class HistoricoSemanaIT {

    private static final String SENHA = "Senha@123";
    private static final Instant TERCA = Instant.parse("2026-10-27T15:00:00Z");
    private static final Instant QUARTA = Instant.parse("2026-10-28T15:00:00Z");
    private static final LocalDate SEGUNDA = LocalDate.of(2026, 10, 26);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TarefaRepository tarefaRepository;

    @Autowired
    PlanoRepository planoRepository;

    @Autowired
    BlocoPlanoRepository blocoPlanoRepository;

    @Autowired
    ExecucaoRepository execucaoRepository;

    @Autowired
    XpEventoRepository xpEventoRepository;

    private String accessToken;
    private UUID usuarioId;

    @BeforeEach
    void limparELogar() {
        jdbcTemplate.update("delete from xp_evento");
        jdbcTemplate.update("delete from execucao");
        jdbcTemplate.update("delete from bloco_plano");
        jdbcTemplate.update("delete from plano");
        jdbcTemplate.update("delete from tarefa");
        jdbcTemplate.update("delete from refresh_token");
        jdbcTemplate.update("delete from capacidade_override");
        jdbcTemplate.update("delete from capacidade_semanal");
        jdbcTemplate.update("delete from usuario");

        String email = "hist-sem-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity(
                "/usuarios",
                json(Map.of("nome", "Hist", "email", email, "senha", SENHA)),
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
    void t5_semanaAgregaVariosDiasERejeitaNaoSegunda() {
        seedDia(LocalDate.of(2026, 10, 27), TERCA, 60, 90);
        seedDia(LocalDate.of(2026, 10, 28), QUARTA, 30, 45);

        ResponseEntity<Map> semana = restTemplate.exchange(
                "/historico/semana?semanaInicio=" + SEGUNDA,
                HttpMethod.GET,
                autenticado(),
                Map.class);

        assertThat(semana.getStatusCode()).isEqualTo(OK);
        assertThat(semana.getBody().get("blocosConcluidos")).isEqualTo(2);
        assertThat(semana.getBody().get("minutosTrabalhados")).isEqualTo(90);
        assertThat(semana.getBody().get("xpGanho")).isEqualTo(135);
        Map periodo = (Map) semana.getBody().get("periodo");
        assertThat(periodo.get("escopo")).isEqualTo("SEMANA");
        assertThat(periodo.get("inicio")).isEqualTo(SEGUNDA.toString());
        assertThat(periodo.get("fim")).isEqualTo("2026-11-01");

        ResponseEntity<Map> invalido = restTemplate.exchange(
                "/historico/semana?semanaInicio=2026-10-27",
                HttpMethod.GET,
                autenticado(),
                Map.class);
        assertThat(invalido.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(invalido.getBody().get("title")).isEqualTo("semanaInicio inválido");
    }

    @Test
    void semanaVaziaDeveDevolverZeros() {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/historico/semana?semanaInicio=" + SEGUNDA,
                HttpMethod.GET,
                autenticado(),
                Map.class);
        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("tarefasFinalizadas")).isEqualTo(0);
        assertThat(response.getBody().get("blocosConcluidos")).isEqualTo(0);
        assertThat(response.getBody().get("minutosTrabalhados")).isEqualTo(0);
        assertThat(response.getBody().get("xpGanho")).isEqualTo(0);
    }

    @Test
    void domingoComoInicioDeveRetornar400ComTitleSemConsultarMetricas() {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/historico/semana?semanaInicio=2026-11-01",
                HttpMethod.GET,
                autenticado(),
                Map.class);
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("semanaInicio inválido");
        assertThat(response.getBody().get("semanaInicio")).isEqualTo("2026-11-01");
    }

    @Test
    void dataMalformadaDeveRetornar400ComTitle() {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/historico/semana?semanaInicio=segunda",
                HttpMethod.GET,
                autenticado(),
                Map.class);
        assertThat(response.getStatusCode().is4xxClientError()).isTrue();
        assertThat(response.getBody().get("title")).isIn(
                "Requisição inválida", "Parâmetro inválido", "Parâmetro obrigatório ausente");
    }

    @Test
    void t6_semanaSemToken401() {
        ResponseEntity<Map> response = restTemplate.getForEntity(
                "/historico/semana?semanaInicio=" + SEGUNDA,
                Map.class);
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void deveRetornar400ComTitleQuandoSemanaNaoComecaNaSegunda() {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/historico/semana?semanaInicio=2026-10-27",
                HttpMethod.GET,
                autenticado(),
                Map.class);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("semanaInicio inválido");
    }

    @Test
    void deveRetornarZerosQuandoUsuarioNaoTemAtividadeNaSemana() {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/historico/semana?semanaInicio=" + SEGUNDA,
                HttpMethod.GET,
                autenticado(),
                Map.class);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("tarefasFinalizadas")).isEqualTo(0);
        assertThat(response.getBody().get("blocosConcluidos")).isEqualTo(0);
        assertThat(response.getBody().get("minutosTrabalhados")).isEqualTo(0);
        assertThat(response.getBody().get("xpGanho")).isEqualTo(0);
    }

    private ResponseEntity<List> porDia(String query) {
        return restTemplate.exchange("/historico/semana/dias" + query, HttpMethod.GET, autenticado(), List.class);
    }

    @Test
    void serieDiariaDeveTrazer7ItensComAtividadeSoNaTerca() {
        seedDia(LocalDate.of(2026, 10, 27), TERCA, 60, 90);

        ResponseEntity<List> response = porDia("?inicio=" + SEGUNDA);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).hasSize(7);
        Map terca = (Map) response.getBody().get(1);
        assertThat(((Map) terca.get("periodo")).get("inicio")).isEqualTo("2026-10-27");
        assertThat(terca.get("blocosConcluidos")).isEqualTo(1);
        assertThat(terca.get("minutosTrabalhados")).isEqualTo(60);
        assertThat(terca.get("xpGanho")).isEqualTo(90);
        for (int i : new int[] {0, 2, 3, 4, 5, 6}) {
            assertThat(((Map) response.getBody().get(i)).get("xpGanho")).isEqualTo(0);
        }
    }

    @Test
    void serieDiariaComInicioForaDaSegundaDeveDar400ComTitle() {
        ResponseEntity<Map> response = restTemplate.exchange("/historico/semana/dias?inicio=2026-10-27",
                HttpMethod.GET, autenticado(), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("semanaInicio inválido");
    }

    @Test
    void serieDiariaComDataMalformadaOuAusenteDeveDar400() {
        for (String query : new String[] {"?inicio=segunda", ""}) {
            ResponseEntity<Map> response = restTemplate.exchange("/historico/semana/dias" + query,
                    HttpMethod.GET, autenticado(), Map.class);
            assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(response.getBody().get("title")).isIn("Parâmetro inválido", "Parâmetro obrigatório ausente");
        }
    }

    @Test
    void serieDiariaDeveContarDomingo2330BrtNoDomingo() {
        // 23:30 BRT de domingo 01/11 = 02:30Z de 02/11 (UTC-3)
        Instant domingoNoite = Instant.parse("2026-11-02T02:30:00Z");
        seedDia(LocalDate.of(2026, 11, 1), domingoNoite, 20, 10);

        List<Map> itens = porDia("?inicio=" + SEGUNDA).getBody();

        assertThat(itens.get(6).get("blocosConcluidos")).isEqualTo(1);
        assertThat(porDia("?inicio=2026-11-02").getBody()).extracting(i -> ((Map) i).get("blocosConcluidos"))
                .containsOnly(0);
    }

    @Test
    void serieDiariaDeveIgnorarAtividadeDeOutroUsuario() {
        seedDia(LocalDate.of(2026, 10, 27), TERCA, 60, 90);
        String email = "hist-outro-" + UUID.randomUUID() + "@email.com";
        restTemplate.postForEntity("/usuarios", json(Map.of("nome", "O", "email", email, "senha", SENHA)), Map.class);
        String tokenOutro = restTemplate.postForEntity("/auth/login", json(Map.of("email", email, "senha", SENHA)), Map.class)
                .getBody().get("accessToken").toString();
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(tokenOutro);

        List<Map> itens = restTemplate.exchange("/historico/semana/dias?inicio=" + SEGUNDA, HttpMethod.GET,
                new HttpEntity<>(h), List.class).getBody();

        assertThat(itens).extracting(i -> i.get("xpGanho")).containsOnly(0);
    }

    @Test
    void serieDiariaSomadaDeveIgualarOResumoSemanal() {
        seedDia(LocalDate.of(2026, 10, 27), TERCA, 60, 90);
        seedDia(LocalDate.of(2026, 10, 28), QUARTA, 30, 45);

        List<Map> itens = porDia("?inicio=" + SEGUNDA).getBody();
        Map semana = restTemplate.exchange("/historico/semana?semanaInicio=" + SEGUNDA, HttpMethod.GET,
                autenticado(), Map.class).getBody();

        assertThat(itens.stream().mapToInt(i -> (Integer) i.get("xpGanho")).sum()).isEqualTo(semana.get("xpGanho"));
        assertThat(itens.stream().mapToInt(i -> (Integer) i.get("minutosTrabalhados")).sum())
                .isEqualTo(semana.get("minutosTrabalhados"));
        assertThat(itens.stream().mapToInt(i -> (Integer) i.get("blocosConcluidos")).sum())
                .isEqualTo(semana.get("blocosConcluidos"));
    }

    @Test
    void serieDiariaSemTokenDeveDar401() {
        assertThat(restTemplate.getForEntity("/historico/semana/dias?inicio=" + SEGUNDA, Map.class).getStatusCode())
                .isEqualTo(UNAUTHORIZED);
    }

    private void seedDia(LocalDate dataPlano, Instant concluidoEm, int minutos, int xp) {
        UUID tarefaId = UUID.randomUUID();
        tarefaRepository.save(new Tarefa(
                tarefaId, usuarioId, "T", "d", Prioridade.MEDIA,
                concluidoEm, StatusTarefa.EM_PROGRESSO, 120, concluidoEm, concluidoEm
        ));
        UUID planoId = UUID.randomUUID();
        planoRepository.save(new Plano(
                planoId, usuarioId, dataPlano, 1, StatusPlano.APROVADO,
                false, null, null, concluidoEm, concluidoEm, concluidoEm
        ));
        UUID blocoId = UUID.randomUUID();
        blocoPlanoRepository.save(new BlocoPlano(
                blocoId, planoId, tarefaId, minutos, 1, concluidoEm, concluidoEm
        ));
        UUID execucaoId = UUID.randomUUID();
        execucaoRepository.save(new Execucao(
                execucaoId, usuarioId, blocoId, StatusExecucao.CONCLUIDO,
                concluidoEm, concluidoEm, null, concluidoEm, concluidoEm
        ));
        xpEventoRepository.save(new XpEvento(
                UUID.randomUUID(), usuarioId, TipoXpEvento.BLOCO_CONCLUIDO, execucaoId, xp, concluidoEm
        ));
    }

    private HttpEntity<Void> autenticado() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        return new HttpEntity<>(headers);
    }

    private static HttpEntity<Map<String, Object>> json(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
