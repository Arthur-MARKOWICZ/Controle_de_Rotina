package com.controlerotina.execucao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Instant;
import java.time.LocalDate;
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
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class ExecucaoPausaIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-10-27T12:00:00Z");
    private static final LocalDate DIA = LocalDate.of(2026, 10, 27);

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
    UsuarioRepository usuarioRepository;

    private String accessToken;
    private UUID usuarioId;
    private UUID blocoId;

    @BeforeEach
    void cadastrarELogar() {
        jdbcTemplate.update("delete from execucao_pausa");
        jdbcTemplate.update("delete from execucao");
        jdbcTemplate.update("delete from bloco_plano");
        jdbcTemplate.update("delete from plano");
        jdbcTemplate.update("delete from tarefa");
        jdbcTemplate.update("delete from refresh_token");
        jdbcTemplate.update("delete from capacidade_override");
        jdbcTemplate.update("delete from capacidade_semanal");
        jdbcTemplate.update("delete from xp_evento");
        jdbcTemplate.update("delete from usuario");

        String email = "exec-pausa-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity(
                "/usuarios", json(Map.of("nome", "Pausa", "email", email, "senha", SENHA)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity(
                "/auth/login", json(Map.of("email", email, "senha", SENHA)), Map.class);
        accessToken = login.getBody().get("accessToken").toString();
        usuarioId = jdbcTemplate.queryForObject("select id from usuario where email = ?", UUID.class, email);

        UUID tarefaId = UUID.randomUUID();
        tarefaRepository.save(new Tarefa(
                tarefaId, usuarioId, "Tarefa pausa", "desc", Prioridade.MEDIA,
                AGORA, StatusTarefa.PENDENTE, 60, AGORA, AGORA));
        UUID planoId = UUID.randomUUID();
        planoRepository.save(new Plano(
                planoId, usuarioId, DIA, 1, StatusPlano.APROVADO, false, null, null, AGORA, AGORA, AGORA));
        blocoId = UUID.randomUUID();
        blocoPlanoRepository.save(new BlocoPlano(blocoId, planoId, tarefaId, 60, 1, AGORA, AGORA));
    }

    @Test
    void devePausarExecucaoEmAndamento() {
        UUID execucaoId = iniciar();

        ResponseEntity<Map> pausa = post("/execucoes/" + execucaoId + "/pausar");

        assertThat(pausa.getStatusCode()).isEqualTo(OK);
        assertThat(pausa.getBody().get("status")).isEqualTo("EM_ANDAMENTO");
        assertThat(pausa.getBody().get("pausaAtiva")).isEqualTo(true);
        assertThat(pausa.getBody().get("pausaIniciadaEm")).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from execucao_pausa where execucao_id = ? and encerrado_em is null",
                Integer.class, execucaoId)).isEqualTo(1);
    }

    @Test
    void deveRetomarFocoEAcumularSegundosDaPausa() {
        UUID execucaoId = iniciar();
        jdbcTemplate.update(
                "update execucao set iniciado_em = iniciado_em - interval '5 minutes' where id = ?",
                execucaoId);
        post("/execucoes/" + execucaoId + "/pausar");
        jdbcTemplate.update(
                "update execucao_pausa set iniciado_em = iniciado_em - interval '90 seconds' where execucao_id = ?",
                execucaoId);

        ResponseEntity<Map> retomada = post("/execucoes/" + execucaoId + "/retomar");

        assertThat(retomada.getStatusCode()).isEqualTo(OK);
        assertThat(retomada.getBody().get("pausaAtiva")).isEqualTo(false);
        assertThat(retomada.getBody().get("pausaIniciadaEm")).isNull();
        assertThat(((Number) retomada.getBody().get("segundosPausaAcumulados")).intValue()).isGreaterThanOrEqualTo(90);
    }

    @Test
    void deveRestaurarPausaAtivaNaSessaoAtiva() {
        UUID execucaoId = iniciar();
        post("/execucoes/" + execucaoId + "/pausar");

        ResponseEntity<Map> ativa = restTemplate.exchange(
                "/execucoes/ativa", HttpMethod.GET, autenticado(), Map.class);

        assertThat(ativa.getStatusCode()).isEqualTo(OK);
        Map<?, ?> execucao = (Map<?, ?>) ativa.getBody().get("execucao");
        assertThat(execucao.get("pausaAtiva")).isEqualTo(true);
        assertThat(execucao.get("pausaIniciadaEm")).isNotNull();
    }

    @Test
    void deveRetornar409QuandoPausarExecucaoJaPausada() {
        UUID execucaoId = iniciar();
        post("/execucoes/" + execucaoId + "/pausar");

        ResponseEntity<Map> segunda = post("/execucoes/" + execucaoId + "/pausar");

        assertThat(segunda.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(segunda.getBody().get("title")).isEqualTo("Execução já pausada");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from execucao_pausa where execucao_id = ?", Integer.class, execucaoId)).isEqualTo(1);
    }

    @Test
    void deveRetornar409QuandoRetomarSemPausa() {
        UUID execucaoId = iniciar();

        ResponseEntity<Map> retomada = post("/execucoes/" + execucaoId + "/retomar");

        assertThat(retomada.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(retomada.getBody().get("title")).isEqualTo("Execução não está pausada");
        assertThat(jdbcTemplate.queryForObject("select count(*) from execucao_pausa", Integer.class)).isZero();
    }

    @Test
    void deveRetornar409QuandoPausarExecucaoConcluida() {
        UUID execucaoId = iniciar();
        post("/execucoes/" + execucaoId + "/concluir");

        ResponseEntity<Map> pausa = post("/execucoes/" + execucaoId + "/pausar");

        assertThat(pausa.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(pausa.getBody().get("title")).isEqualTo("Execução não está em andamento");
        assertThat(jdbcTemplate.queryForObject("select count(*) from execucao_pausa", Integer.class)).isZero();
    }

    @Test
    void deveRetornar404QuandoPausarExecucaoDeOutroUsuario() {
        UUID outro = UUID.randomUUID();
        usuarioRepository.save(new Usuario(
                outro, "outro-pausa-" + UUID.randomUUID() + "@email.com", "hash", "Outro", AGORA, AGORA));
        UUID tarefaOutro = UUID.randomUUID();
        tarefaRepository.save(new Tarefa(
                tarefaOutro, outro, "Outra", "d", Prioridade.BAIXA, AGORA, StatusTarefa.PENDENTE, 30, AGORA, AGORA));
        UUID planoOutro = UUID.randomUUID();
        planoRepository.save(new Plano(
                planoOutro, outro, DIA, 1, StatusPlano.APROVADO, false, null, null, AGORA, AGORA, AGORA));
        UUID blocoOutro = UUID.randomUUID();
        blocoPlanoRepository.save(new BlocoPlano(blocoOutro, planoOutro, tarefaOutro, 30, 1, AGORA, AGORA));
        UUID execucaoOutro = UUID.randomUUID();
        execucaoRepository.save(new Execucao(
                execucaoOutro, outro, blocoOutro, StatusExecucao.EM_ANDAMENTO, AGORA, null, null, AGORA, AGORA));

        ResponseEntity<Map> pausa = post("/execucoes/" + execucaoOutro + "/pausar");

        assertThat(pausa.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(pausa.getBody().get("title")).isEqualTo("Execução não encontrada");
        assertThat(jdbcTemplate.queryForObject(
                "select status from execucao where id = ?", String.class, execucaoOutro)).isEqualTo("EM_ANDAMENTO");
    }

    @Test
    void deveRetornar401QuandoPausarSemToken() {
        UUID execucaoId = iniciar();

        ResponseEntity<Map> pausa = restTemplate.exchange(
                "/execucoes/" + execucaoId + "/pausar",
                HttpMethod.POST,
                new HttpEntity<>(new HttpHeaders()),
                Map.class);

        assertThat(pausa.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(pausa.getBody().get("title")).isEqualTo("Não autorizado");
        assertThat(jdbcTemplate.queryForObject("select count(*) from execucao_pausa", Integer.class)).isZero();
    }

    @Test
    void deveFecharPausaAoConcluirEDescontarXp() {
        UUID execucaoId = iniciar();
        jdbcTemplate.update(
                "update execucao set iniciado_em = iniciado_em - interval '30 minutes' where id = ?", execucaoId);
        post("/execucoes/" + execucaoId + "/pausar");
        jdbcTemplate.update(
                "update execucao_pausa set iniciado_em = iniciado_em - interval '10 minutes' where execucao_id = ?",
                execucaoId);

        ResponseEntity<Map> concluida = post("/execucoes/" + execucaoId + "/concluir");

        assertThat(concluida.getStatusCode()).isEqualTo(OK);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from execucao_pausa where execucao_id = ? and encerrado_em is null",
                Integer.class, execucaoId)).isZero();
        Map<?, ?> xp = (Map<?, ?>) concluida.getBody().get("xp");
        // 30 min de relógio − 10 min de pausa = 20 efetivos; 20 < 80% de 60 → 20 × 1.5 = 30; bônus 3 → 33
        assertThat(((Number) xp.get("ganhoNesteRequest")).intValue()).isEqualTo(33);
    }

    @Test
    void deveFecharPausaAoAbortarSemConcederXp() {
        UUID execucaoId = iniciar();
        post("/execucoes/" + execucaoId + "/pausar");

        ResponseEntity<Map> abortada = post("/execucoes/" + execucaoId + "/abortar");

        assertThat(abortada.getStatusCode()).isEqualTo(OK);
        assertThat(abortada.getBody().get("status")).isEqualTo("ABORTADO");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from execucao_pausa where encerrado_em is null", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from xp_evento", Integer.class)).isZero();
    }

    private UUID iniciar() {
        ResponseEntity<Map> iniciada = restTemplate.exchange(
                "/execucoes/iniciar", HttpMethod.POST,
                autenticadoJson(Map.of("blocoId", blocoId.toString())), Map.class);
        assertThat(iniciada.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(iniciada.getBody().get("id").toString());
    }

    private ResponseEntity<Map> post(String path) {
        return restTemplate.exchange(path, HttpMethod.POST, autenticado(), Map.class);
    }

    private HttpEntity<Void> autenticado() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        return new HttpEntity<>(headers);
    }

    private HttpEntity<Map<String, Object>> autenticadoJson(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private static HttpEntity<Map<String, Object>> json(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
