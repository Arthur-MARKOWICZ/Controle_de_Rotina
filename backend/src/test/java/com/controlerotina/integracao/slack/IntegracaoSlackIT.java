package com.controlerotina.integracao.slack;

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
import org.junit.jupiter.params.provider.CsvSource;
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
import com.controlerotina.integracao.IntegracaoStateService;

/** Endpoints /integracoes/slack e exportação, com o Slack simulado. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureTestRestTemplate
@Testcontainers
class IntegracaoSlackIT {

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
    @Autowired IntegracaoStateService stateService;

    private static final String TESTE = "Conexão com o Rotina confirmada. O resumo do dia chega aqui às 07:00.";

    private String tokenA;
    private UUID usuarioA;
    private String tokenB;
    private UUID usuarioB;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        SLACK.reset();
        tokenA = cadastrarELogar("s-a-" + UUID.randomUUID() + "@email.com");
        usuarioA = idDe(tokenA);
        tokenB = cadastrarELogar("s-b-" + UUID.randomUUID() + "@email.com");
        usuarioB = idDe(tokenB);
    }

    // ---------- status e instalar ----------

    @Test
    void statusSemConexaoDeveVirDesconectadoEDisponivel() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/integracoes/slack", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("disponivel", true).containsEntry("conectado", false)
                .containsEntry("situacao", null).containsEntry("canal", null)
                .containsEntry("erroEnvio", null).containsEntry("conectadoEm", null);
    }

    @Test
    void statusNaoDeveMostrarConexaoDeOutroUsuario() {
        conectar(tokenA);

        assertThat(chamar(HttpMethod.GET, "/integracoes/slack", tokenB, null).getBody())
                .containsEntry("conectado", false).containsEntry("conectadoEm", null);
    }

    @ParameterizedTest
    @CsvSource({"GET,/integracoes/slack", "GET,/integracoes/slack/instalar", "DELETE,/integracoes/slack",
            "PUT,/integracoes/slack/destino", "POST,/integracoes/slack/conexoes"})
    void semLoginDeveDar401(String metodo, String caminho) {
        conectar(tokenA);

        ResponseEntity<Map> response = chamar(HttpMethod.valueOf(metodo), caminho, null,
                Map.of("code", "c", "state", "s"));

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(conexoes(usuarioA)).isEqualTo(1);
    }

    @Test
    void instalarDeveDevolverUrlComStateDoProprioUsuario() {
        String url = chamar(HttpMethod.GET, "/integracoes/slack/instalar", tokenA, null).getBody().get("url").toString();

        assertThat(url).startsWith(ChaveSlackTeste.AUTHORIZE + "?").contains("state=")
                .doesNotContain("chat:write.public", "segredo-slack");
        assertThat(SLACK.chamadas).isEmpty();
    }

    // ---------- conectar ----------

    @Test
    void deveConectarComDestinoPorMensagemDiretaSemExporCredencial() {
        ResponseEntity<Map> response = confirmar(tokenA, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody()).containsEntry("conectado", true).containsEntry("situacao", "ATIVA")
                .containsEntry("canal", null).containsEntry("conectadoEm", "2026-12-22T10:00:00Z")
                .doesNotContainKeys("token", "botToken", "teamId", "slackUserId", "canalId");
        assertThat(response.getBody().toString()).doesNotContain("xoxb-token-secreto");
        assertThat(linha(usuarioA)).containsEntry("team_id", "T12345678").containsEntry("slack_user_id", "U11111111")
                .containsEntry("canal", null).containsEntry("canal_id", null);
        String gravado = linha(usuarioA).get("bot_token_cifrado").toString();
        assertThat(gravado).doesNotContain("xoxb-token-secreto");
        assertThat(cifrador.decifrar(gravado)).isEqualTo("xoxb-token-secreto");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ausente", "expirado", "outro-usuario", "outro-provedor"})
    void stateInvalidoNaoDeveChamarOSlackNemGravar(String caso) {
        String state = switch (caso) {
            case "ausente" -> "lixo";
            case "expirado" -> state(tokenA);
            case "outro-usuario" -> state(tokenB);
            default -> stateService.emitir("google", usuarioA);
        };
        if (caso.equals("expirado")) {
            relogio.agora = AGORA.plus(IntegracaoStateService.VALIDADE).plusSeconds(1);
        }

        ResponseEntity<Map> response = confirmar(tokenA, state);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "State inválido");
        assertThat(conexoes(usuarioA)).isZero();
        assertThat(SLACK.chamadas).isEmpty();
    }

    @Test
    void codigoOuStateVaziosDevemDar400() {
        ResponseEntity<Map> response = chamar(HttpMethod.POST, "/integracoes/slack/conexoes", tokenA,
                Map.of("code", "", "state", ""));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Dados inválidos");
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void jaConectadoDeveDar409SemMudarAConexao() {
        conectar(tokenA);
        Map<String, Object> antes = linha(usuarioA);
        SLACK.reset();

        ResponseEntity<Map> response = confirmar(tokenA, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Slack já conectado");
        assertThat(linha(usuarioA)).isEqualTo(antes);
        assertThat(SLACK.chamadas).isEmpty();
    }

    @Test
    void confirmacaoConcorrenteDeveDar409PelaConstraint() {
        SLACK.resposta = chamada -> {
            jdbc.update("""
                    INSERT INTO slack_conexao (id, usuario_id, team_id, slack_user_id, bot_token_cifrado, situacao, created_at)
                    VALUES (?, ?, 'T-OUTRA', 'U-OUTRA', 'x', 'ATIVA', now())
                    """, UUID.randomUUID(), usuarioA);
            return SlackFalso.acesso("xoxb-2", "U22222222");
        };

        ResponseEntity<Map> response = confirmar(tokenA, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Slack já conectado");
        assertThat(linha(usuarioA)).containsEntry("team_id", "T-OUTRA");
    }

    @Test
    void codigoRecusadoDeveDar400SemGravar() {
        SLACK.resposta = c -> erro("invalid_code");

        ResponseEntity<Map> response = confirmar(tokenA, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Código de autorização inválido");
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void slackForaNaConexaoDeveDar502SemGravar() {
        SLACK.resposta = c -> status(INTERNAL_SERVER_ERROR);

        ResponseEntity<Map> response = confirmar(tokenA, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "Slack indisponível");
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void reconectarRevogadaDeveReativarMantendoODestino() {
        conectar(tokenA);
        jdbc.update("""
                UPDATE slack_conexao SET situacao = 'REVOGADA', canal = '#time', canal_id = 'C0123456789'
                WHERE usuario_id = ?""", usuarioA);
        SLACK.reset();
        SLACK.resposta = c -> SlackFalso.acesso("xoxb-novo", "U11111111");

        ResponseEntity<Map> response = confirmar(tokenA, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody()).containsEntry("situacao", "ATIVA").containsEntry("canal", "#time");
        assertThat(conexoes(usuarioA)).isEqualTo(1);
        assertThat(linha(usuarioA)).containsEntry("canal_id", "C0123456789");
        assertThat(cifrador.decifrar(linha(usuarioA).get("bot_token_cifrado").toString())).isEqualTo("xoxb-novo");
    }

    @Test
    void reconectarEmOutroWorkspaceDeveVoltarParaMensagemDireta() {
        conectar(tokenA);
        jdbc.update("""
                UPDATE slack_conexao SET situacao = 'REVOGADA', team_id = 'T-ANTIGO', canal = '#time',
                    canal_id = 'C0123456789' WHERE usuario_id = ?""", usuarioA);

        ResponseEntity<Map> response = confirmar(tokenA, state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody()).containsEntry("situacao", "ATIVA").containsEntry("canal", null);
        assertThat(linha(usuarioA)).containsEntry("team_id", "T12345678").containsEntry("canal", null)
                .containsEntry("canal_id", null);
    }

    // ---------- destino ----------

    @ParameterizedTest
    @CsvSource({"time,#time", "#time,#time", "equipe.dev_1-á,#equipe.dev_1-á", "C0123456789,C0123456789",
            "G0123456789,G0123456789",
            "Geral,#geral", "#Geral,#geral", "DEVELOPERS,#developers"})
    void canalValidoDeveEnviarTesteEGravarNomeEId(String digitado, String gravado) {
        conectar(tokenA);
        SLACK.reset();
        SLACK.resposta = c -> enviado("C0AAAAAAAA1");

        ResponseEntity<Map> response = destino(tokenA, digitado);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("canal", gravado);
        assertThat(linha(usuarioA)).containsEntry("canal", gravado).containsEntry("canal_id", "C0AAAAAAAA1");
        assertThat(SLACK.mensagens()).singleElement().satisfies(m -> {
            assertThat(m.canal()).isEqualTo(gravado);
            assertThat(m.texto()).isEqualTo(TESTE);
        });
    }

    @Test
    void voltarParaMensagemDiretaDeveUsarOUsuarioDaConexaoELimparOErro() {
        conectar(tokenA);
        destino(tokenA, "time");
        jdbc.update("UPDATE slack_conexao SET erro_envio = 'not_in_channel' WHERE usuario_id = ?", usuarioA);
        SLACK.reset();

        ResponseEntity<Map> response = destino(tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("canal", null).containsEntry("erroEnvio", null);
        assertThat(linha(usuarioA)).containsEntry("canal", null).containsEntry("canal_id", null);
        assertThat(SLACK.mensagens()).singleElement()
                .satisfies(m -> assertThat(m.canal()).isEqualTo("U11111111"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "meu canal", "@ana", "#", "U0123456789", "W0123456789", "D0123456789", "#U0123456789", "#D0123456789"})
    void destinoMalformadoOuDePessoaDeveDar400SemEnviar(String valor) {
        conectar(tokenA);
        SLACK.reset();

        ResponseEntity<Map> response = destino(tokenA, valor);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Canal inválido");
        assertThat(linha(usuarioA)).containsEntry("canal", null);
        assertThat(SLACK.chamadas).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"not_in_channel|O bot não está no canal",
            "channel_not_found|Canal não encontrado", "is_archived|Canal arquivado"})
    void canalRecusadoDeveDar422EManterODestinoAnterior(String codigo, String titulo) {
        conectar(tokenA);
        destino(tokenA, "antigo");
        Map<String, Object> antes = linha(usuarioA);
        SLACK.resposta = c -> erro(codigo);

        ResponseEntity<Map> response = destino(tokenA, "novo");

        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody()).containsEntry("title", titulo);
        assertThat(linha(usuarioA)).isEqualTo(antes);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"429|503|Limite do Slack atingido", "500|502|Slack indisponível"})
    void falhaDoSlackNoTesteDeveManterODestino(int doSlack, int daApi, String titulo) {
        conectar(tokenA);
        SLACK.resposta = c -> status(org.springframework.http.HttpStatus.valueOf(doSlack));

        ResponseEntity<Map> response = destino(tokenA, "time");

        assertThat(response.getStatusCode().value()).isEqualTo(daApi);
        assertThat(response.getBody()).containsEntry("title", titulo);
        assertThat(linha(usuarioA)).containsEntry("canal", null);
    }

    @Test
    void acessoRevogadoNoTesteDeveMarcarRevogadaSemTrocarODestino() {
        conectar(tokenA);
        SLACK.resposta = c -> erro("token_revoked");

        ResponseEntity<Map> response = destino(tokenA, "time");

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "Acesso ao Slack revogado");
        assertThat(linha(usuarioA)).containsEntry("situacao", "REVOGADA").containsEntry("canal", null);
    }

    @Test
    void destinoSemConexaoDeveDar404SemTocarNaDeOutroUsuario() {
        conectar(tokenA);
        SLACK.reset();

        ResponseEntity<Map> response = destino(tokenB, "time");

        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(response.getBody()).containsEntry("title", "Slack não conectado");
        assertThat(linha(usuarioA)).containsEntry("canal", null);
        assertThat(SLACK.chamadas).isEmpty();
    }

    // ---------- desconectar, exportar, excluir ----------

    @Test
    void desconectarDeveApagarALinhaSemChamarOSlackNemAfetarOColega() {
        conectar(tokenA);
        conectar(tokenB);
        SLACK.reset();

        ResponseEntity<Map> response = chamar(HttpMethod.DELETE, "/integracoes/slack", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(conexoes(usuarioA)).isZero();
        assertThat(conexoes(usuarioB)).isEqualTo(1);
        assertThat(SLACK.chamadas).isEmpty();
    }

    @Test
    void desconectarRevogadaDeveDar204() {
        conectar(tokenA);
        jdbc.update("UPDATE slack_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);

        assertThat(chamar(HttpMethod.DELETE, "/integracoes/slack", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void desconectarDuasVezesDeveDar404NaSegunda() {
        conectar(tokenA);
        chamar(HttpMethod.DELETE, "/integracoes/slack", tokenA, null);

        ResponseEntity<Map> response = chamar(HttpMethod.DELETE, "/integracoes/slack", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(response.getBody()).containsEntry("title", "Slack não conectado");
    }

    @Test
    void exportDeveTrazerSituacaoDestinoEDataSemCredencial() {
        conectar(tokenA);
        destino(tokenA, "time");

        Map<?, ?> export = chamar(HttpMethod.GET, "/me/export", tokenA, null).getBody();

        assertThat((Map<String, Object>) export.get("slack")).containsOnlyKeys("situacao", "canal", "conectadoEm")
                .containsEntry("situacao", "ATIVA").containsEntry("canal", "#time")
                .containsEntry("conectadoEm", "2026-12-22T10:00:00Z");
        assertThat(export.toString()).doesNotContain("xoxb-token-secreto")
                .doesNotContain(linha(usuarioA).get("bot_token_cifrado").toString());
        assertThat(chamar(HttpMethod.GET, "/me/export", tokenB, null).getBody().get("slack")).isNull();
    }

    @Test
    void excluirContaDeveApagarAConexao() {
        conectar(tokenA);

        assertThat(chamar(HttpMethod.DELETE, "/me", tokenA, Map.of("senhaAtual", SENHA)).getStatusCode())
                .isEqualTo(NO_CONTENT);

        assertThat(conexoes(usuarioA)).isZero();
    }

    private String state(String token) {
        String url = chamar(HttpMethod.GET, "/integracoes/slack/instalar", token, null).getBody().get("url").toString();
        return org.springframework.web.util.UriComponentsBuilder.fromUriString(url).build()
                .getQueryParams().getFirst("state");
    }

    private ResponseEntity<Map> confirmar(String token, String state) {
        return chamar(HttpMethod.POST, "/integracoes/slack/conexoes", token, Map.of("code", "cod-1", "state", state));
    }

    private void conectar(String token) {
        assertThat(confirmar(token, state(token)).getStatusCode()).isEqualTo(CREATED);
    }

    private ResponseEntity<Map> destino(String token, String canal) {
        return chamar(HttpMethod.PUT, "/integracoes/slack/destino", token,
                java.util.Collections.singletonMap("canal", canal));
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
