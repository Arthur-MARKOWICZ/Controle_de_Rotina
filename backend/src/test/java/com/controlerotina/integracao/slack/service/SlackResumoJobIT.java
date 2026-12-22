package com.controlerotina.integracao.slack.service;

import static com.controlerotina.integracao.slack.SlackFalso.enviado;
import static com.controlerotina.integracao.slack.SlackFalso.erro;
import static com.controlerotina.integracao.slack.SlackFalso.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.slack.ChaveSlackTeste;
import com.controlerotina.integracao.slack.SlackFalso;
import com.controlerotina.integracao.slack.repository.SlackConexaoRepository;
import com.controlerotina.shared.lock.PostgresAdvisoryLock;

/** Envio das 07:00 com banco real, Slack simulado e relógio fixo. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureTestRestTemplate
@Testcontainers
class SlackResumoJobIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-12-22T10:00:00Z"); // terça, 07:00 BRT

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    static final SlackFalso SLACK = new SlackFalso();

    @DynamicPropertySource
    static void slack(DynamicPropertyRegistry registry) {
        registry.add("app.slack.client-id", () -> "cid-slack");
        registry.add("app.slack.client-secret", () -> "segredo-slack");
        registry.add("app.slack.redirect-uri", () -> "http://localhost:5173/perfil/integracoes/slack/retorno");
        registry.add("app.slack.token-encryption-key", () -> ChaveSlackTeste.CHAVE);
        registry.add("app.slack.authorize-url", () -> ChaveSlackTeste.AUTHORIZE);
        registry.add("app.slack.api-url", () -> ChaveSlackTeste.API);
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        RestClient.Builder slackBuilder() {
            return SLACK.builder;
        }

        @Bean
        @Primary
        Relogio relogio() {
            return new Relogio();
        }
    }

    static class Relogio extends Clock {
        volatile Instant agora = AGORA;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(agora, zone);
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired Relogio relogio;

    private final TokenCifrador cifrador = new TokenCifrador(ChaveSlackTeste.CHAVE);
    @Autowired SlackResumoJob job;
    @Autowired SlackConexaoRepository repository;
    @Autowired PostgresAdvisoryLock lock;

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 22);

    private UUID usuarioA;
    private UUID usuarioB;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        SLACK.reset();
        jdbc.update("DELETE FROM slack_conexao");
        usuarioA = idDe(cadastrarELogar("j-a-" + UUID.randomUUID() + "@email.com"));
        usuarioB = idDe(cadastrarELogar("j-b-" + UUID.randomUUID() + "@email.com"));
    }

    @Test
    void deveEnviarPlanoAprovadoPorMensagemDiretaNaOrdemDosBlocos() {
        conexao(usuarioA, "UA0000001", null, null);
        UUID plano = plano(usuarioA, HOJE, 1, "APROVADO");
        bloco(plano, usuarioA, "Segundo", 45, 2);
        bloco(plano, usuarioA, "Primeiro", 90, 1);

        job.enviarResumos();

        assertThat(SLACK.mensagens()).singleElement().satisfies(m -> {
            assertThat(m.canal()).isEqualTo("UA0000001");
            assertThat(m.autorizacao()).isEqualTo("Bearer xoxb-UA0000001");
            assertThat(m.texto()).isEqualTo("*Rotina de terça, 22/12*\n1. Primeiro, 1h30\n2. Segundo, 45 min");
        });
        assertThat(linha(usuarioA).get("ultimo_envio")).hasToString("2026-12-22");
    }

    @Test
    void deveEnviarParaOIdDoCanalEAvisarQuandoAguardaAprovacao() {
        conexao(usuarioA, "UA0000001", "#time", "C0123456789");
        comPlano(usuarioA, "RASCUNHO");

        job.enviarResumos();

        assertThat(SLACK.mensagens()).singleElement().satisfies(m -> {
            assertThat(m.canal()).isEqualTo("C0123456789");
            assertThat(m.texto()).endsWith("_Plano aguardando sua aprovação_");
        });
    }

    @Test
    void semPlanoOuSemBlocosNaoDeveEnviarNada() {
        conexao(usuarioA, "UA0000001", null, null);
        conexao(usuarioB, "UB0000001", null, null);
        plano(usuarioB, HOJE, 1, "APROVADO");

        job.enviarResumos();

        assertThat(SLACK.chamadas).isEmpty();
    }

    @Test
    void rodadaRepetidaNoMesmoDiaNaoDeveReenviar() {
        conexao(usuarioA, "UA0000001", null, null);
        comPlano(usuarioA, "APROVADO");

        job.enviarResumos();
        job.enviarResumos();

        assertThat(SLACK.mensagens()).hasSize(1);
    }

    @Test
    void lockOcupadoNaoDeveEnviarNemMarcar() {
        conexao(usuarioA, "UA0000001", null, null);
        comPlano(usuarioA, "APROVADO");

        boolean obteve = lock.tryWithLock(SlackResumoJob.LOCK_ENVIO_RESUMO, job::enviarResumos);

        assertThat(obteve).isTrue();
        assertThat(SLACK.chamadas).isEmpty();
        assertThat(linha(usuarioA)).containsEntry("ultimo_envio", null);
    }

    @Test
    void depoisDaMeiaNoiteUtcAindaValeODiaEmBrt() {
        conexao(usuarioA, "UA0000001", null, null);
        comPlano(usuarioA, "APROVADO");
        relogio.agora = Instant.parse("2026-12-23T02:59:00Z"); // 23:59 de 22/12 em BRT

        job.enviarResumos();

        assertThat(SLACK.mensagens()).singleElement()
                .satisfies(m -> assertThat(m.texto()).startsWith("*Rotina de terça, 22/12*"));
        assertThat(linha(usuarioA).get("ultimo_envio")).hasToString("2026-12-22");
    }

    @Test
    void conexaoRevogadaNaoDeveReceber() {
        conexao(usuarioA, "UA0000001", null, null);
        jdbc.update("UPDATE slack_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);
        comPlano(usuarioA, "APROVADO");

        job.enviarResumos();

        assertThat(SLACK.chamadas).isEmpty();
    }

    @Test
    void acessoRevogadoDeveMarcarRevogadaEPararDeEnviar() {
        conexao(usuarioA, "UA0000001", null, null);
        comPlano(usuarioA, "APROVADO");
        SLACK.resposta = c -> erro("account_inactive");

        job.enviarResumos();

        assertThat(linha(usuarioA)).containsEntry("situacao", "REVOGADA");
        SLACK.reset();
        jdbc.update("UPDATE slack_conexao SET ultimo_envio = NULL WHERE usuario_id = ?", usuarioA);
        job.enviarResumos();
        assertThat(SLACK.chamadas).isEmpty();
    }

    @Test
    void erroDeCanalDeveSerRegistradoSemCairParaMensagemDireta() {
        conexao(usuarioA, "UA0000001", "#time", "C0123456789");
        comPlano(usuarioA, "APROVADO");
        SLACK.resposta = c -> erro("is_archived");

        job.enviarResumos();

        assertThat(SLACK.mensagens()).hasSize(1);
        assertThat(linha(usuarioA)).containsEntry("erro_envio", "is_archived").containsEntry("situacao", "ATIVA")
                .containsEntry("canal", "#time").containsEntry("canal_id", "C0123456789");
    }

    @Test
    void sucessoDeveLimparOErroAnterior() {
        conexao(usuarioA, "UA0000001", "#time", "C0123456789");
        jdbc.update("UPDATE slack_conexao SET erro_envio = 'not_in_channel' WHERE usuario_id = ?", usuarioA);
        comPlano(usuarioA, "APROVADO");

        job.enviarResumos();

        assertThat(linha(usuarioA)).containsEntry("erro_envio", null);
    }

    @Test
    void falhaTransitoriaDeUmNaoImpedeOOutroENaoEhReenviada() {
        conexao(usuarioA, "UA0000001", null, null);
        conexao(usuarioB, "UB0000001", null, null);
        comPlano(usuarioA, "APROVADO");
        comPlano(usuarioB, "APROVADO");
        SLACK.resposta = c -> c.canal().equals("UA0000001") ? status(INTERNAL_SERVER_ERROR) : enviado("D0000000001");

        job.enviarResumos();
        job.enviarResumos();

        assertThat(SLACK.mensagens()).extracting(SlackFalso.Chamada::canal)
                .containsExactlyInAnyOrder("UA0000001", "UB0000001");
        assertThat(linha(usuarioA)).containsEntry("erro_envio", "falha_envio").containsEntry("situacao", "ATIVA");
        assertThat(linha(usuarioB)).containsEntry("erro_envio", null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"429", "restricted_action"})
    void limiteDeTaxaOuErroDesconhecidoDevemSerRegistradosSemReenvio(String falha) {
        conexao(usuarioA, "UA0000001", null, null);
        comPlano(usuarioA, "APROVADO");
        SLACK.resposta = c -> falha.equals("429") ? status(TOO_MANY_REQUESTS) : erro(falha);

        job.enviarResumos();
        job.enviarResumos();

        assertThat(SLACK.mensagens()).hasSize(1);
        assertThat(linha(usuarioA)).containsEntry("erro_envio", "falha_envio").containsEntry("situacao", "ATIVA");
    }

    @Test
    void tokenQueNaoDecifraDeveSerRegistradoSemChamarOSlack() {
        conexao(usuarioA, "UA0000001", null, null);
        jdbc.update("UPDATE slack_conexao SET bot_token_cifrado = 'lixo' WHERE usuario_id = ?", usuarioA);
        comPlano(usuarioA, "APROVADO");

        job.enviarResumos();

        assertThat(SLACK.chamadas).isEmpty();
        assertThat(linha(usuarioA)).containsEntry("erro_envio", "falha_envio");
    }

    @Test
    void marcarEnvioSoVenceUmaVezPorDia() {
        conexao(usuarioA, "UA0000001", null, null);
        UUID id = (UUID) linha(usuarioA).get("id");

        assertThat(repository.marcarEnvio(id, HOJE)).isEqualTo(1);
        assertThat(repository.marcarEnvio(id, HOJE)).isZero();
        assertThat(repository.marcarEnvio(id, HOJE.minusDays(1))).isZero();
        assertThat(repository.marcarEnvio(id, HOJE.plusDays(1))).isEqualTo(1);
    }

    private void conexao(UUID usuario, String usuarioSlack, String canal, String canalId) {
        jdbc.update("""
                INSERT INTO slack_conexao (id, usuario_id, team_id, slack_user_id, bot_token_cifrado, canal, canal_id,
                    situacao, created_at)
                VALUES (?, ?, 'T12345678', ?, ?, ?, ?, 'ATIVA', now())
                """, UUID.randomUUID(), usuario, usuarioSlack, cifrador.cifrar("xoxb-" + usuarioSlack), canal, canalId);
    }

    private void comPlano(UUID usuario, String status) {
        bloco(plano(usuario, HOJE, 1, status), usuario, "Tarefa", 30, 1);
    }

    private UUID plano(UUID usuario, LocalDate data, int versao, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO plano (id, usuario_id, data, versao, status, tem_conflito, gerado_em, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, false, now(), now(), now())
                """, id, usuario, data, versao, status);
        return id;
    }

    private void bloco(UUID plano, UUID usuario, String titulo, int minutos, int ordem) {
        UUID tarefa = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos, created_at, updated_at, deleted_at)
                VALUES (?, ?, ?, '', 'MEDIA', NULL, 'PENDENTE', ?, now(), now(), NULL)
                """, tarefa, usuario, titulo, minutos);
        jdbc.update("""
                INSERT INTO bloco_plano (id, plano_id, tarefa_id, duracao_minutos, ordem, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, now(), now())
                """, UUID.randomUUID(), plano, tarefa, minutos, ordem);
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        return restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class)
                .getBody().get("accessToken").toString();
    }

    private UUID idDe(String token) {
        return UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
    }

    private ResponseEntity<Map> chamar(HttpMethod method, String path, String token, Object corpo) {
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

    private long conexoes(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM slack_conexao WHERE usuario_id = ?", Long.class, usuario);
    }

    private Map<String, Object> linha(UUID usuario) {
        return jdbc.queryForMap("SELECT * FROM slack_conexao WHERE usuario_id = ?", usuario);
    }
}
