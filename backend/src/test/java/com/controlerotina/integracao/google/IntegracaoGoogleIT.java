package com.controlerotina.integracao.google;

import static com.controlerotina.integracao.google.ChaveGoogleTeste.API;
import static com.controlerotina.integracao.google.ChaveGoogleTeste.REVOKE;
import static com.controlerotina.integracao.google.ChaveGoogleTeste.TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.IntegracaoStateService;
import com.controlerotina.integracao.google.repository.GoogleCalendarConexaoRepository;

/** Conexão com o Google Calendar ponta a ponta, com o Google simulado por {@link MockRestServiceServer}. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureTestRestTemplate
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class IntegracaoGoogleIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final String CAL = "cal-dedicado";
    private static final String REFRESH = "1//refresh-token-secreto";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    static final RestClient.Builder BUILDER = RestClient.builder();
    static final MockRestServiceServer GOOGLE = MockRestServiceServer.bindTo(BUILDER).ignoreExpectOrder(true).build();

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        registry.add("app.google.client-id", () -> "cid-123");
        registry.add("app.google.client-secret", () -> "segredo-do-cliente");
        registry.add("app.google.redirect-uri", () -> "http://localhost:5173/perfil/integracoes/google/retorno");
        registry.add("app.google.token-encryption-key", () -> ChaveGoogleTeste.CHAVE);
        registry.add("app.google.oauth-url", () -> ChaveGoogleTeste.OAUTH);
        registry.add("app.google.token-url", () -> TOKEN);
        registry.add("app.google.revoke-url", () -> REVOKE);
        registry.add("app.google.calendar-api-url", () -> API);
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        RestClient.Builder googleBuilder() {
            return BUILDER;
        }

        /** A carga inicial é coberta em GoogleCalendarGatilhoIT; aqui ela é descartada para não competir com o mock. */
        @Bean(name = "googleSyncExecutor")
        java.util.concurrent.Executor googleSyncExecutor() {
            return r -> { };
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
    @Autowired IntegracaoStateService stateService;
    private final TokenCifrador cifrador = new TokenCifrador(ChaveGoogleTeste.CHAVE);
    @Autowired GoogleCalendarConexaoRepository conexaoRepository;

    private String tokenA;
    private UUID usuarioA;
    private String tokenB;
    private UUID usuarioB;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        GOOGLE.reset();
        tokenA = cadastrarELogar("g-a-" + UUID.randomUUID() + "@email.com");
        usuarioA = idDe(tokenA);
        tokenB = cadastrarELogar("g-b-" + UUID.randomUUID() + "@email.com");
        usuarioB = idDe(tokenB);
    }

    // ---------- caminho feliz ----------

    @Test
    void deveConectarConsultarEDesconectar() {
        String url = chamar(HttpMethod.GET, "/integracoes/google/instalar", tokenA, null).getBody().get("url").toString();
        assertThat(url).startsWith(ChaveGoogleTeste.OAUTH + "?")
                .contains("access_type=offline", "prompt=consent", "calendar.app.created");

        esperarTrocaDeCodigo(REFRESH);
        esperarCriacaoDoCalendario();
        ResponseEntity<Map> confirmada = confirmar(tokenA, "cod-1", stateDe(url));

        assertThat(confirmada.getStatusCode()).isEqualTo(CREATED);
        assertThat(confirmada.getBody()).containsEntry("conectado", true).containsEntry("disponivel", true)
                .containsEntry("situacao", "ATIVA").containsEntry("conectadoEm", "2026-12-01T15:00:00Z")
                .doesNotContainKeys("calendarId", "refreshToken", "token");
        assertThat(chamar(HttpMethod.GET, "/integracoes/google", tokenA, null).getBody())
                .containsEntry("conectado", true).containsEntry("situacao", "ATIVA");
        GOOGLE.verify();
        GOOGLE.reset();

        esperarDesconexaoCompleta(HttpStatus.NO_CONTENT);
        assertThat(chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(chamar(HttpMethod.GET, "/integracoes/google", tokenA, null).getBody())
                .containsEntry("conectado", false).containsEntry("situacao", null);
        assertThat(conexoes(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void refreshTokenDeveFicarCifradoNoBancoEVoltarAoOriginal() {
        conectar(tokenA, REFRESH);

        String gravado = jdbc.queryForObject(
                "SELECT refresh_token_cifrado FROM google_calendar_conexao WHERE usuario_id = ?", String.class, usuarioA);

        assertThat(gravado).isNotEqualTo(REFRESH).doesNotContain(REFRESH);
        assertThat(cifrador.decifrar(gravado)).isEqualTo(REFRESH);
    }

    // ---------- anomalias ----------

    @Test
    void stateDeOutroProvedorNaoDeveGravarNada() {
        String stateGithub = stateService.emitir("github", usuarioA);

        ResponseEntity<Map> response = confirmar(tokenA, "cod-1", stateGithub);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "State inválido");
        assertThat(conexoes(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void stateDeOutroUsuarioNaoDeveGravarNada() {
        ResponseEntity<Map> response = confirmar(tokenB, "cod-1", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "State inválido");
        assertThat(conexoes(usuarioB)).isZero();
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void segundaConexaoNaoDeveChamarOGoogleNemCriarSegundoCalendario() {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();
        esperarTrocaDeCodigo("1//outro-refresh"); // sem scope de agenda: não amplia nada

        ResponseEntity<Map> response = confirmar(tokenA, "cod-2", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Google Calendar já conectado");
        assertThat(conexoes(usuarioA)).isEqualTo(1);
        GOOGLE.verify();
    }

    @Test
    void reconectarConexaoRevogadaDeveReativarComNovoToken() {
        conectar(tokenA, REFRESH);
        jdbc.update("UPDATE google_calendar_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);
        GOOGLE.reset();
        esperarTrocaDeCodigo("1//novo-refresh");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"" + CAL + "\"}", MediaType.APPLICATION_JSON));

        ResponseEntity<Map> response = confirmar(tokenA, "cod-3", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody()).containsEntry("situacao", "ATIVA");
        assertThat(conexoes(usuarioA)).isEqualTo(1);
        assertThat(cifrador.decifrar(jdbc.queryForObject(
                "SELECT refresh_token_cifrado FROM google_calendar_conexao WHERE usuario_id = ?", String.class, usuarioA)))
                .isEqualTo("1//novo-refresh");
        GOOGLE.verify();
    }

    @Test
    void reconectarComCalendarioApagadoDeveCriarOutroEDescartarVinculos() {
        conectar(tokenA, REFRESH);
        jdbc.update("UPDATE google_calendar_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);
        UUID tarefa = tarefaDe(usuarioA);
        jdbc.update("""
                INSERT INTO google_calendar_evento (tarefa_id, conexao_id, data_dia, titulo, sincronizado_em)
                SELECT ?, id, '2026-12-10', 'T', now() FROM google_calendar_conexao WHERE usuario_id = ?
                """, tarefa, usuarioA);
        GOOGLE.reset();
        esperarTrocaDeCodigo("1//novo-refresh");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        GOOGLE.expect(requestTo(API + "/calendars")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"cal-novo\"}", MediaType.APPLICATION_JSON));

        assertThat(confirmar(tokenA, "cod-3", state(tokenA)).getStatusCode()).isEqualTo(CREATED);

        assertThat(jdbc.queryForObject("SELECT calendar_id FROM google_calendar_conexao WHERE usuario_id = ?",
                String.class, usuarioA)).isEqualTo("cal-novo");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM google_calendar_evento WHERE tarefa_id = ?",
                Long.class, tarefa)).isZero();
    }

    @Test
    void statusSemConexaoENaoDeveMostrarConexaoDeOutroUsuario() {
        conectar(tokenA, REFRESH);

        assertThat(chamar(HttpMethod.GET, "/integracoes/google", tokenB, null).getBody())
                .containsEntry("disponivel", true).containsEntry("conectado", false)
                .containsEntry("situacao", null).containsEntry("conectadoEm", null);
    }

    @Test
    void statusDeConexaoRevogadaDeveDizerConectadoComSituacaoRevogada() {
        conectar(tokenA, REFRESH);
        jdbc.update("UPDATE google_calendar_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);

        assertThat(chamar(HttpMethod.GET, "/integracoes/google", tokenA, null).getBody())
                .containsEntry("conectado", true).containsEntry("situacao", "REVOGADA");
    }

    @Test
    void desconectarConexaoRevogadaDeveRemoverSoOLocalSemChamarOGoogle() {
        conectar(tokenA, REFRESH);
        jdbc.update("UPDATE google_calendar_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);
        GOOGLE.reset();

        assertThat(chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(conexoes(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void desconectarComCalendarioJaApagadoNoGoogleDeveConcluirOLocal() {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();
        esperarRenovacao();
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        esperarRevogacao(HttpStatus.OK);

        assertThat(chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(conexoes(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void desconectarComTokenJaRecusadoPeloGoogleDeveConcluirOLocal() {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"invalid_grant\"}"));

        assertThat(chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(conexoes(usuarioA)).isZero();
    }

    // ---------- erros ----------

    @Test
    void stateExpiradoDeveDar400SemChamarOGoogle() {
        String state = state(tokenA);
        relogio.agora = AGORA.plus(Duration.ofMinutes(11));

        ResponseEntity<Map> response = confirmar(tokenA, "cod-1", state);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "State inválido");
        assertThat(conexoes(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void codigoRecusadoPeloGoogleDeveDar400SemCriarCalendario() {
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"invalid_grant\"}"));

        ResponseEntity<Map> response = confirmar(tokenA, "cod-usado", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Código de autorização inválido");
        assertThat(conexoes(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void googleSemRefreshTokenDeveDar400SemGravar() {
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withSuccess("{\"access_token\":\"at-1\"}", MediaType.APPLICATION_JSON));

        ResponseEntity<Map> response = confirmar(tokenA, "cod-1", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Código de autorização inválido");
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void googleForaDoArNaConfirmacaoDeveDar502SemGravar() {
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        ResponseEntity<Map> response = confirmar(tokenA, "cod-1", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "Google indisponível");
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void falhaAoCriarCalendarioDeveDar502SemGravar() {
        esperarTrocaDeCodigo(REFRESH);
        GOOGLE.expect(requestTo(API + "/calendars")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        ResponseEntity<Map> response = confirmar(tokenA, "cod-1", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "Google indisponível");
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void codeOuStateEmBrancoDeveDar400() {
        assertThat(chamar(HttpMethod.POST, "/integracoes/google/conexoes", tokenA,
                Map.of("code", " ", "state", state(tokenA))).getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(chamar(HttpMethod.POST, "/integracoes/google/conexoes", tokenA,
                Map.of("code", "c")).getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(conexoes(usuarioA)).isZero();
    }

    @Test
    void googleFalhandoAoApagarCalendarioDeveDar502EManterConexao() {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();
        esperarRenovacao();
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        ResponseEntity<Map> response = chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("title", "Google indisponível");
        assertThat(conexoes(usuarioA)).isEqualTo(1);
        assertThat(response.getBody().toString()).doesNotContain(REFRESH);
    }

    @Test
    void googleFalhandoAoRevogarTokenDeveDar502EManterConexao() {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();
        esperarRenovacao();
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andRespond(withStatus(HttpStatus.NO_CONTENT));
        esperarRevogacao(HttpStatus.INTERNAL_SERVER_ERROR);

        assertThat(chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null).getStatusCode()).isEqualTo(BAD_GATEWAY);
        assertThat(conexoes(usuarioA)).isEqualTo(1);
    }

    @Test
    void desconectarSemConexaoDeveDar404SemChamarOGoogle() {
        ResponseEntity<Map> response = chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null);

        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(response.getBody()).containsEntry("title", "Conexão com Google Calendar não encontrada");
        GOOGLE.verify();
    }

    @Test
    void semTokenDeveDar401() {
        assertThat(chamar(HttpMethod.GET, "/integracoes/google/instalar", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.GET, "/integracoes/google", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.POST, "/integracoes/google/conexoes", null,
                Map.of("code", "c", "state", "s")).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.DELETE, "/integracoes/google", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    // ---------- lease (design D8) ----------

    @Test
    void leaseDeveSerAdquiridaPorUmaSoRodadaELiberada() {
        conectar(tokenA, REFRESH);
        UUID id = conexaoId(usuarioA);

        assertThat(conexaoRepository.adquirirLease(id, AGORA, AGORA.plusSeconds(120))).isEqualTo(1);
        assertThat(conexaoRepository.adquirirLease(id, AGORA.plusSeconds(1), AGORA.plusSeconds(121))).isZero();

        assertThat(conexaoRepository.liberarLease(id)).isEqualTo(1);
        assertThat(conexaoRepository.adquirirLease(id, AGORA.plusSeconds(2), AGORA.plusSeconds(122))).isEqualTo(1);
    }

    @Test
    void leaseVencidaDeveSerRetomadaPorOutraRodada() {
        conectar(tokenA, REFRESH);
        UUID id = conexaoId(usuarioA);
        conexaoRepository.adquirirLease(id, AGORA, AGORA.plusSeconds(120));

        assertThat(conexaoRepository.adquirirLease(id, AGORA.plusSeconds(121), AGORA.plusSeconds(241))).isEqualTo(1);
    }

    @Test
    void leaseDeUmaConexaoNaoDeveTravarOutra() {
        conectar(tokenA, REFRESH);
        conectar(tokenB, "1//outro");
        conexaoRepository.adquirirLease(conexaoId(usuarioA), AGORA, AGORA.plusSeconds(120));

        assertThat(conexaoRepository.adquirirLease(conexaoId(usuarioB), AGORA, AGORA.plusSeconds(120))).isEqualTo(1);
    }

    // ---------- LGPD e exclusão de conta ----------

    @Test
    void exportDeveTrazerSituacaoEDataSemTokenNemCalendarId() {
        conectar(tokenA, REFRESH);

        ResponseEntity<String> bruto = restTemplate.exchange(
                "/me/export", HttpMethod.GET, new HttpEntity<>(headers(tokenA)), String.class);
        Map<String, Object> export = chamar(HttpMethod.GET, "/me/export", tokenA, null).getBody();

        assertThat((Map<String, Object>) export.get("googleCalendar"))
                .containsEntry("situacao", "ATIVA").containsEntry("conectadoEm", "2026-12-01T15:00:00Z")
                .containsEntry("janelaOcupacao", null).containsEntry("ocupacao", java.util.List.of())
                .hasSize(4);
        assertThat(bruto.getBody()).doesNotContain(REFRESH).doesNotContain(CAL)
                .doesNotContain(jdbc.queryForObject("SELECT refresh_token_cifrado FROM google_calendar_conexao "
                        + "WHERE usuario_id = ?", String.class, usuarioA));
    }

    @Test
    void exportSemConexaoDeveTrazerNull() {
        Map<String, Object> export = chamar(HttpMethod.GET, "/me/export", tokenA, null).getBody();

        assertThat(export).containsKey("googleCalendar");
        assertThat(export.get("googleCalendar")).isNull();
    }

    @Test
    void excluirContaDeveApagarCalendarioERevogarTokenDepoisDoCommit() {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();
        esperarRenovacao();
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.DELETE))
                .andExpect(request -> assertThat(conexoes(usuarioA)).isZero())
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        esperarRevogacao(HttpStatus.OK);

        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarUsuario(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void googleForaDoArNaoDeveImpedirExclusaoDeContaNemVazarToken(CapturedOutput saida) {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarUsuario(usuarioA)).isZero();
        assertThat(conexoes(usuarioA)).isZero();
        assertThat(saida.getAll()).doesNotContain(REFRESH).doesNotContain("segredo-do-cliente");
    }

    @Test
    void excluirContaSemConexaoNaoDeveChamarOGoogle() {
        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarUsuario(usuarioA)).isZero();
        GOOGLE.verify();
    }

    @Test
    void excluirContaComSenhaErradaNaoDeveApagarNemChamarOGoogle() {
        conectar(tokenA, REFRESH);
        GOOGLE.reset();

        assertThat(excluirConta(tokenA, "Errada@123").getStatusCode()).isEqualTo(UNAUTHORIZED);

        assertThat(contarUsuario(usuarioA)).isEqualTo(1);
        assertThat(conexoes(usuarioA)).isEqualTo(1);
        GOOGLE.verify();
    }

    @Test
    void excluirContaRevogadaNaoDeveChamarOGoogle() {
        conectar(tokenA, REFRESH);
        jdbc.update("UPDATE google_calendar_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);
        GOOGLE.reset();

        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);
        GOOGLE.verify();
    }

    // ---------- helpers ----------

    private void esperarTrocaDeCodigo(String refresh) {
        GOOGLE.expect(requestTo(TOKEN)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"at-1\",\"refresh_token\":\"" + refresh + "\"}",
                        MediaType.APPLICATION_JSON));
    }

    private void esperarCriacaoDoCalendario() {
        GOOGLE.expect(requestTo(API + "/calendars")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"" + CAL + "\"}", MediaType.APPLICATION_JSON));
    }

    private void esperarRenovacao() {
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withSuccess("{\"access_token\":\"at-2\"}", MediaType.APPLICATION_JSON));
    }

    private void esperarRevogacao(HttpStatus status) {
        GOOGLE.expect(requestTo(REVOKE)).andExpect(method(HttpMethod.POST)).andRespond(withStatus(status));
    }

    private void esperarDesconexaoCompleta(HttpStatus statusDoCalendario) {
        esperarRenovacao();
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(statusDoCalendario));
        esperarRevogacao(HttpStatus.OK);
    }

    private void conectar(String token, String refresh) {
        esperarTrocaDeCodigo(refresh);
        esperarCriacaoDoCalendario();
        assertThat(confirmar(token, "cod", state(token)).getStatusCode()).isEqualTo(CREATED);
        GOOGLE.reset();
    }

    private String state(String token) {
        return stateDe(chamar(HttpMethod.GET, "/integracoes/google/instalar", token, null).getBody().get("url").toString());
    }

    private static String stateDe(String url) {
        for (String par : URI.create(url).getRawQuery().split("&")) {
            if (par.startsWith("state=")) {
                return URLDecoder.decode(par.substring("state=".length()), StandardCharsets.UTF_8);
            }
        }
        throw new IllegalStateException("sem state na URL");
    }

    private ResponseEntity<Map> confirmar(String token, String code, String state) {
        return chamar(HttpMethod.POST, "/integracoes/google/conexoes", token, Map.of("code", code, "state", state));
    }

    private ResponseEntity<Map> excluirConta(String token, String senha) {
        return chamar(HttpMethod.DELETE, "/me", token, Map.of("senhaAtual", senha));
    }

    private long conexoes(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM google_calendar_conexao WHERE usuario_id = ?", Long.class, usuario);
    }

    private UUID conexaoId(UUID usuario) {
        return jdbc.queryForObject("SELECT id FROM google_calendar_conexao WHERE usuario_id = ?", UUID.class, usuario);
    }

    private UUID tarefaDe(UUID usuario) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos, created_at, updated_at, deleted_at)
                VALUES (?, ?, 'T', '', 'MEDIA', NULL, 'PENDENTE', 60, now(), now(), NULL)
                """, id, usuario);
        return id;
    }

    private long contarUsuario(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM usuario WHERE id = ?", Long.class, usuario);
    }

    private UUID idDe(String token) {
        return UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return login.getBody().get("accessToken").toString();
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
}
