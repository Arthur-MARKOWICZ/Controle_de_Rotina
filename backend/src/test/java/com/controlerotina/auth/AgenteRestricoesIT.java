package com.controlerotina.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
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

import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.jwt.JwtService;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;

/** Restrições do token origem=MCP que vão além da allowlist (change mcp-ferramentas-completas). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class AgenteRestricoesIT {

    private static final String SENHA = "Senha@123";
    private static final LocalDate TERCA = LocalDate.of(2026, 10, 20);
    private static final Instant AGORA = Instant.parse("2026-10-20T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwtService;

    @Autowired
    PlanoRepository planoRepository;

    @Autowired
    BlocoPlanoRepository blocoPlanoRepository;

    private record Conta(UUID id, String web, String agente) {
    }

    private Conta dono;

    @BeforeEach
    void setUp() {
        dono = novaConta();
    }

    // ---------- conclusão repetida ----------

    @Test
    void deveRetornar409QuandoAgenteRepeteConclusaoSemCriarExecucaoNemXp() {
        String habito = criarHabito(dono);
        assertThat(concluir(dono.agente(), habito, TERCA).getStatusCode()).isEqualTo(OK);
        List<Object> antes = estado(dono);

        ResponseEntity<Map> r = concluir(dono.agente(), habito, TERCA);

        assertJaConcluido(r);
        assertThat(estado(dono)).isEqualTo(antes);
    }

    @Test
    void deveRetornar409QuandoAgenteRepeteConclusaoDeBlocoDoPlanoAprovado() {
        String habito = criarHabito(dono);
        aprovarPlanoCom(dono, habito);
        assertThat(concluir(dono.agente(), habito, TERCA).getStatusCode()).isEqualTo(OK);
        List<Object> antes = estado(dono);

        ResponseEntity<Map> r = concluir(dono.agente(), habito, TERCA);

        assertJaConcluido(r);
        assertThat(estado(dono)).isEqualTo(antes);
    }

    @Test
    void deveRetornar409QuandoAgenteConcluiHabitoJaConcluidoPelaWeb() {
        String habito = criarHabito(dono);
        aprovarPlanoCom(dono, habito);
        assertThat(concluir(dono.web(), habito, TERCA).getStatusCode()).isEqualTo(OK);
        List<Object> antes = estado(dono);

        ResponseEntity<Map> r = concluir(dono.agente(), habito, TERCA);

        assertJaConcluido(r);
        assertThat(estado(dono)).isEqualTo(antes);
    }

    @Test
    void deveAceitarConclusaoDoAgenteEmOutraData() {
        String habito = criarHabito(dono);
        assertThat(concluir(dono.agente(), habito, TERCA).getStatusCode()).isEqualTo(OK);

        ResponseEntity<Map> r = concluir(dono.agente(), habito, TERCA.plusWeeks(1));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody().get("status")).isEqualTo("CONCLUIDO");
        assertThat(r.getBody().get("xp")).isNotNull();
    }

    @Test
    void deveAceitarSegundaConclusaoDaSessaoWeb() {
        String habito = criarHabito(dono);
        aprovarPlanoCom(dono, habito);
        assertThat(concluir(dono.web(), habito, TERCA).getStatusCode()).isEqualTo(OK);

        ResponseEntity<Map> r = concluir(dono.web(), habito, TERCA);

        assertThat(r.getStatusCode()).isEqualTo(OK);
    }

    @Test
    void deveRetornar404QuandoAgenteConcluiHabitoDeOutroUsuarioMesmoJaConcluido() {
        Conta outro = novaConta();
        String habito = criarHabito(outro);
        assertThat(concluir(outro.web(), habito, TERCA).getStatusCode()).isEqualTo(OK);
        List<Object> antes = estado(outro);

        ResponseEntity<Map> r = concluir(dono.agente(), habito, TERCA);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Hábito não encontrado");
        assertThat(estado(outro)).isEqualTo(antes);
    }

    // ---------- campos do GitHub no projeto ----------

    static Stream<Map<String, Object>> camposGithub() {
        Map<String, Object> repoNulo = new HashMap<>();
        repoNulo.put("githubRepoId", null);
        Map<String, Object> flagNula = new HashMap<>();
        flagNula.put("githubCriarIssueAuto", null);
        return Stream.of(
                repoNulo,
                flagNula,
                Map.of("githubRepoId", 123),
                Map.of("githubCriarTarefaAuto", true),
                Map.of("githubCriarIssueAuto", true),
                Map.of("githubCriarIssueAutoAckPublico", true));
    }

    @ParameterizedTest
    @MethodSource("camposGithub")
    void deveRetornar403QuandoAgenteEnviaCampoDoGithubSemAlterarOProjeto(Map<String, Object> github) {
        String projeto = criarProjeto(dono);
        Map<String, Object> antes = linhaProjeto(projeto);
        Map<String, Object> corpo = new HashMap<>(github);
        corpo.put("nome", "Renomeado");
        corpo.put("descricao", "Nova");

        ResponseEntity<Map> r = atualizarProjeto(dono.agente(), projeto, corpo);

        assertThat(r.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(r.getBody().get("title")).isEqualTo("Agente sem permissão");
        assertThat(linhaProjeto(projeto)).isEqualTo(antes);
    }

    @Test
    void deveAceitarPatchDoAgenteSemCamposDoGithub() {
        String projeto = criarProjeto(dono);

        ResponseEntity<Map> r = atualizarProjeto(dono.agente(), projeto, Map.of("nome", "Renomeado"));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody().get("nome")).isEqualTo("Renomeado");
    }

    @Test
    void deveManterPatchComCampoDoGithubNaSessaoWeb() {
        String projeto = criarProjeto(dono);
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("githubRepoId", null);
        corpo.put("nome", "Renomeado");

        ResponseEntity<Map> r = atualizarProjeto(dono.web(), projeto, corpo);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody().get("nome")).isEqualTo("Renomeado");
    }

    @Test
    void deveRetornar404QuandoAgenteAlteraProjetoDeOutroUsuario() {
        Conta outro = novaConta();
        String projeto = criarProjeto(outro);
        Map<String, Object> antes = linhaProjeto(projeto);

        ResponseEntity<Map> r = atualizarProjeto(dono.agente(), projeto, Map.of("nome", "Invadido"));

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Projeto não encontrado");
        assertThat(linhaProjeto(projeto)).isEqualTo(antes);
    }

    // ---------- apoio ----------

    private static void assertJaConcluido(ResponseEntity<Map> r) {
        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody().get("title")).isEqualTo("Hábito já concluído");
    }

    private Conta novaConta() {
        String email = "agente-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class);
        UUID id = jdbc.queryForObject("select id from usuario where email = ?", UUID.class, email);
        return new Conta(id, login.getBody().get("accessToken").toString(),
                jwtService.emitirAccessToken(id, OrigemSessao.MCP));
    }

    private String criarHabito(Conta conta) {
        return criar(conta, "/habitos",
                Map.of("titulo", "Correr", "diasSemana", List.of("TERCA"), "duracaoMinutos", 30));
    }

    private String criarProjeto(Conta conta) {
        return criar(conta, "/projetos", Map.of("nome", "Casa", "descricao", "Original"));
    }

    private String criar(Conta conta, String caminho, Map<String, Object> corpo) {
        ResponseEntity<Map> r = restTemplate.exchange(caminho, HttpMethod.POST,
                new HttpEntity<>(corpo, headers(conta.web())), Map.class);
        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        return r.getBody().get("id").toString();
    }

    private void aprovarPlanoCom(Conta conta, String habito) {
        Plano plano = planoRepository.save(new Plano(
                UUID.randomUUID(), conta.id(), TERCA, 1, StatusPlano.APROVADO,
                false, null, null, AGORA, AGORA, AGORA));
        blocoPlanoRepository.save(new BlocoPlano(
                UUID.randomUUID(), plano.getId(), null, UUID.fromString(habito), 30, 1, AGORA, AGORA));
    }

    private ResponseEntity<Map> concluir(String token, String habito, LocalDate data) {
        return restTemplate.exchange("/habitos/" + habito + "/concluir-direto?data=" + data, HttpMethod.POST,
                new HttpEntity<>(headers(token)), Map.class);
    }

    private ResponseEntity<Map> atualizarProjeto(String token, String projeto, Map<String, Object> corpo) {
        return restTemplate.exchange("/projetos/" + projeto, HttpMethod.PATCH,
                new HttpEntity<>(corpo, headers(token)), Map.class);
    }

    /** Execuções, eventos de XP e XP total da conta: nada disso pode mudar numa recusa. */
    private List<Object> estado(Conta conta) {
        return List.of(
                jdbc.queryForObject("select count(*) from execucao where usuario_id = ?", Integer.class, conta.id()),
                jdbc.queryForObject("select count(*) from xp_evento where usuario_id = ?", Integer.class, conta.id()),
                jdbc.queryForObject("select xp_total from usuario where id = ?", Integer.class, conta.id()));
    }

    private Map<String, Object> linhaProjeto(String projeto) {
        return jdbc.queryForMap("select * from projeto where id = ?", UUID.fromString(projeto));
    }

    private static HttpHeaders headers(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            h.setBearerAuth(token);
        }
        return h;
    }
}
