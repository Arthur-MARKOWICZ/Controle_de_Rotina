package com.controlerotina.integracao.google;

import static com.controlerotina.integracao.google.ChaveGoogleTeste.API;
import static com.controlerotina.integracao.google.ChaveGoogleTeste.REVOKE;
import static com.controlerotina.integracao.google.ChaveGoogleTeste.TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.google.service.GoogleCalendarSyncService;

/** Ocupação da agenda do Google descontada da capacidade, ponta a ponta com o Google simulado. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureTestRestTemplate
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class GoogleOcupacaoIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final String CAL = "cal-dedicado";
    private static final String REFRESH = "1//refresh-token-secreto";

    static final java.util.List<Runnable> AGENDADAS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final String APP = "https://www.googleapis.com/auth/calendar.app.created";
    private static final String AGENDA = "https://www.googleapis.com/auth/calendar.events.owned.readonly";
    private static final String PRIMARY = API + "/calendars/primary/events";
    private static final String OCUPACAO = "/integracoes/google/ocupacao";
    private static final LocalDate HOJE = LocalDate.of(2026, 12, 1);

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

        /** As rodadas agendadas só ficam na fila; o teste sincroniza à mão. */
        @Bean(name = "googleSyncExecutor")
        java.util.concurrent.Executor googleSyncExecutor() {
            return AGENDADAS::add;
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
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired Relogio relogio;
    @Autowired GoogleCalendarSyncService syncService;

    private String tokenA;
    private UUID usuarioA;
    private String tokenB;
    private UUID usuarioB;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        GOOGLE.reset();
        AGENDADAS.clear();
        tokenA = cadastrarELogar("o-a-" + UUID.randomUUID() + "@email.com");
        usuarioA = idDe(tokenA);
        tokenB = cadastrarELogar("o-b-" + UUID.randomUUID() + "@email.com");
        usuarioB = idDe(tokenB);
    }

    // ---------- consentimento ----------

    @Test
    void instalarComOcupacaoDevePedirOEscopoDeLeitura() {
        assertThat(urlDeInstalar(tokenA, "")).contains("calendar.app.created").doesNotContain("events.owned.readonly");
        assertThat(urlDeInstalar(tokenA, "?ocupacao=true"))
                .contains("calendar.app.created", "calendar.events.owned.readonly");
    }

    @Test
    void comDescontoConfiguradoInstalarDeveManterOEscopoDeLeitura() {
        conectar(tokenA, APP + " " + AGENDA);
        assertThat(salvarJanela(tokenA, "18:00", "23:00").getStatusCode()).isEqualTo(OK);

        assertThat(urlDeInstalar(tokenA, "")).contains("calendar.events.owned.readonly");
    }

    @Test
    void ampliarAPermissaoDeveManterOCalendarioDedicado() {
        conectar(tokenA, APP);
        assertThat(status(tokenA)).containsEntry("permissaoAgenda", false).containsEntry("janelaOcupacao", null);
        trocarCodigoCom(APP + " " + AGENDA);
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"" + CAL + "\"}", MediaType.APPLICATION_JSON));

        ResponseEntity<Map> response = confirmar(tokenA, "cod-2", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody()).containsEntry("permissaoAgenda", true).containsEntry("situacao", "ATIVA");
        assertThat(jdbc.queryForObject("SELECT calendar_id FROM google_calendar_conexao WHERE usuario_id = ?",
                String.class, usuarioA)).isEqualTo(CAL);
        assertThat(conexoes(usuarioA)).isEqualTo(1);
        GOOGLE.verify();
    }

    @Test
    void leituraDesmarcadaNoConsentimentoDeveDar409SemMudarAConexao() {
        conectar(tokenA, APP);
        String tokenAntes = refreshCifrado(usuarioA);
        trocarCodigoCom(APP);

        ResponseEntity<Map> response = confirmar(tokenA, "cod-2", state(tokenA));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Google Calendar já conectado");
        assertThat(refreshCifrado(usuarioA)).isEqualTo(tokenAntes);
        assertThat(status(tokenA)).containsEntry("permissaoAgenda", false);
    }

    @Test
    void consentimentoSoComLeituraNaoDeveSubstituirOToken() {
        conectar(tokenA, APP);
        String tokenAntes = refreshCifrado(usuarioA);
        trocarCodigoCom(AGENDA);

        assertThat(confirmar(tokenA, "cod-2", state(tokenA)).getStatusCode()).isEqualTo(CONFLICT);

        assertThat(refreshCifrado(usuarioA)).isEqualTo(tokenAntes);
        assertThat(status(tokenA)).containsEntry("permissaoAgenda", false);
    }

    // ---------- janela ----------

    @Test
    void ativarDeveGravarAJanelaEAgendarALeituraSemEsperar() {
        conectar(tokenA, APP + " " + AGENDA);
        AGENDADAS.clear();

        ResponseEntity<Map> response = salvarJanela(tokenA, "18:00", "23:00");

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody()).containsEntry("permissaoAgenda", true)
                .containsEntry("janelaOcupacao", Map.of("inicio", "18:00", "fim", "23:00"));
        assertThat(AGENDADAS).hasSize(1);
        GOOGLE.verify(); // nenhuma chamada ao Google dentro do PUT
    }

    @Test
    void janelaInvalidaDeveDar400EManterAAnterior() {
        conectar(tokenA, APP + " " + AGENDA);
        salvarJanela(tokenA, "18:00", "23:00");

        for (Map<String, String> corpo : List.of(
                Map.of("inicio", "20:00", "fim", "20:00"),
                Map.of("inicio", "22:00", "fim", "19:00"),
                Map.of("inicio", "19:00"),
                Map.of("fim", "19:00"))) {
            assertThat(chamar(HttpMethod.PUT, OCUPACAO, tokenA, corpo).getStatusCode())
                    .as(corpo.toString()).isEqualTo(BAD_REQUEST);
        }

        assertThat(status(tokenA)).containsEntry("janelaOcupacao", Map.of("inicio", "18:00", "fim", "23:00"));
    }

    @Test
    void semPermissaoOuRevogadaDeveDar409SemGravar() {
        conectar(tokenA, APP);
        conectar(tokenB, APP + " " + AGENDA);
        jdbc.update("UPDATE google_calendar_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioB);

        for (String token : List.of(tokenA, tokenB)) {
            ResponseEntity<Map> response = salvarJanela(token, "18:00", "23:00");
            assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
            assertThat(response.getBody()).containsEntry("title", "Permissão de agenda não concedida");
            assertThat(status(token)).containsEntry("janelaOcupacao", null);
        }
    }

    @Test
    void semConexaoPropriaDeveDar404SemTocarNaDeOutroUsuario() {
        conectar(tokenA, APP + " " + AGENDA);
        salvarJanela(tokenA, "18:00", "23:00");

        ResponseEntity<Map> put = salvarJanela(tokenB, "08:00", "09:00");
        ResponseEntity<Map> delete = chamar(HttpMethod.DELETE, OCUPACAO, tokenB, null);

        for (ResponseEntity<Map> response : List.of(put, delete)) {
            assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
            assertThat(response.getBody()).containsEntry("title", "Conexão com Google Calendar não encontrada");
        }
        assertThat(status(tokenA)).containsEntry("janelaOcupacao", Map.of("inicio", "18:00", "fim", "23:00"));
    }

    @Test
    void semSessaoDeveDar401() {
        assertThat(salvarJanela(null, "18:00", "23:00").getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.DELETE, OCUPACAO, null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void desativarDuasVezesDeveDar204EDevolverACapacidadeDeclarada() {
        ativarComReuniaoDe1h(tokenA);
        capacidadeHoje(tokenA, 3);

        assertThat(chamar(HttpMethod.DELETE, OCUPACAO, tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(chamar(HttpMethod.DELETE, OCUPACAO, tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(linhas(usuarioA)).isZero();
        assertThat(status(tokenA)).containsEntry("janelaOcupacao", null);
        assertThat(resolvidaHoje(tokenA)).containsEntry("minutosOcupados", 0).containsEntry("horas", 3);
    }

    // ---------- leitura e desconto ----------

    @Test
    void respostasDevemInformarODescontoSemAlterarACapacidadeDeclarada() {
        capacidadeHoje(tokenA, 3);
        ativarComReuniaoDe1h(tokenA);

        assertThat(resolvidaHoje(tokenA)).containsEntry("horas", 3).containsEntry("minutosOcupados", 60);
        assertThat(calendarioHoje(tokenA)).containsEntry("capacidadeMinutos", 120).containsEntry("minutosOcupados", 60);
    }

    @Test
    void ocupacaoDeUmUsuarioNaoDeveDescontarDeOutro() {
        capacidadeHoje(tokenB, 3);
        ativarComReuniaoDe1h(tokenA);

        assertThat(resolvidaHoje(tokenB)).containsEntry("minutosOcupados", 0);
        assertThat(calendarioHoje(tokenB)).containsEntry("capacidadeMinutos", 180);
    }

    @Test
    void geracaoEAjusteDevemUsarACapacidadeDisponivel() {
        capacidadeHoje(tokenA, 3);
        ativarComReuniaoDe1h(tokenA);
        List<UUID> tarefas = List.of(tarefa(usuarioA), tarefa(usuarioA), tarefa(usuarioA));

        Map<String, Object> plano = gerarPlano(tokenA);

        assertThat(minutosDosBlocos(plano)).isEqualTo(120);
        UUID fora = tarefas.stream().filter(id -> !plano.get("blocos").toString().contains(id.toString()))
                .findFirst().orElseThrow();
        ResponseEntity<Map> ajustado = chamar(HttpMethod.POST, "/planos/" + plano.get("id") + "/blocos", tokenA,
                Map.of("tarefaId", fora.toString()));
        assertThat(ajustado.getStatusCode()).isEqualTo(CREATED);
        assertThat(ajustado.getBody()).containsEntry("temConflito", true);
    }

    @Test
    void ocupacaoMaiorQueACapacidadeDeveZerarODiaSemBlocos() {
        capacidadeHoje(tokenA, 2);
        conectar(tokenA, APP + " " + AGENDA);
        salvarJanela(tokenA, "18:00", "23:00");
        sincronizarCom(evento("18:00", "23:00"));
        tarefa(usuarioA);

        Map<String, Object> plano = gerarPlano(tokenA);

        assertThat(minutosDosBlocos(plano)).isZero();
        assertThat(calendarioHoje(tokenA)).containsEntry("capacidadeMinutos", 0).containsEntry("minutosOcupados", 120);
    }

    @Test
    void conexaoRevogadaNaoDeveDescontar() {
        capacidadeHoje(tokenA, 3);
        ativarComReuniaoDe1h(tokenA);
        jdbc.update("UPDATE google_calendar_conexao SET situacao = 'REVOGADA' WHERE usuario_id = ?", usuarioA);

        assertThat(resolvidaHoje(tokenA)).containsEntry("minutosOcupados", 0);
        assertThat(calendarioHoje(tokenA)).containsEntry("capacidadeMinutos", 180);
    }

    @Test
    void googleForaDoArDeveManterAUltimaOcupacaoEOPlanoSerGeradoSemChamarOGoogle() {
        capacidadeHoje(tokenA, 3);
        ativarComReuniaoDe1h(tokenA);
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        syncService.sincronizar(usuarioA);
        GOOGLE.reset();
        tarefa(usuarioA);
        tarefa(usuarioA);
        tarefa(usuarioA);

        Map<String, Object> plano = gerarPlano(tokenA);

        assertThat(minutosDosBlocos(plano)).isEqualTo(120);
        assertThat(linhas(usuarioA)).isEqualTo(1);
        GOOGLE.verify();
    }

    @Test
    void respostaMalformadaNaoDeveMudarAOcupacaoGuardada() {
        ativarComReuniaoDe1h(tokenA);
        prepararRodada();
        GOOGLE.expect(requestTo(startsWith(PRIMARY)))
                .andRespond(withSuccess("isto não é json", MediaType.APPLICATION_JSON));

        syncService.sincronizar(usuarioA);

        assertThat(minutosGuardados(usuarioA)).isEqualTo(60);
    }

    @Test
    void leituraNaoDeveDescontarDeNovoNemAlterarPlanoJaGerado() {
        capacidadeHoje(tokenA, 3);
        conectar(tokenA, APP + " " + AGENDA);
        salvarJanela(tokenA, "18:00", "23:00");
        tarefa(usuarioA);
        tarefa(usuarioA);
        tarefa(usuarioA);
        Map<String, Object> antes = gerarPlano(tokenA);

        sincronizarCom(evento("18:00", "23:00"));

        assertThat(chamar(HttpMethod.GET, "/planos?data=" + HOJE, tokenA, null).getBody().get("blocos"))
                .isEqualTo(antes.get("blocos"));
    }

    @Test
    void leituraNaoDeveGravarNemLogarConteudoDoEvento(CapturedOutput saida) {
        conectar(tokenA, APP + " " + AGENDA);
        salvarJanela(tokenA, "18:00", "23:00");

        sincronizarCom(evento("19:00", "20:00").replace("\"status\"",
                "\"summary\":\"Consulta sigilosa\",\"description\":\"exame\",\"status\""));

        assertThat(saida.getAll()).doesNotContain("Consulta sigilosa");
        assertThat(jdbc.queryForList("SELECT column_name FROM information_schema.columns "
                + "WHERE table_name = 'google_calendar_ocupacao'", String.class))
                .containsExactlyInAnyOrder("conexao_id", "data_dia", "minutos");
    }

    @Test
    void emDiaComJanelaOCompromissoDeveConsumirAJanelaENaoAsHorasDeclaradas() {
        capacidadeHoje(tokenA, 2);
        ativarComReuniaoDe1h(tokenA);
        // HOJE é terça
        assertThat(restTemplate.exchange("/capacidades/janelas", HttpMethod.PUT,
                new HttpEntity<>(List.of(Map.of("diaSemana", "TERCA", "inicio", "18:00", "fim", "23:00")),
                        headers(tokenA)), String.class).getStatusCode()).isEqualTo(OK);

        assertThat(resolvidaHoje(tokenA))
                .containsEntry("minutosOcupados", 0).containsEntry("minutosForaDasJanelas", 0);
        assertThat(calendarioHoje(tokenA)).containsEntry("capacidadeMinutos", 120);
    }

    // ---------- concorrência ----------

    @Test
    void desativarDuranteAAmpliacaoNaoDeveRessuscitarAJanela() {
        conectar(tokenA, APP);
        jdbc.update("UPDATE google_calendar_conexao SET ocupacao_inicio = '18:00', ocupacao_fim = '23:00' "
                + "WHERE usuario_id = ?", usuarioA);
        trocarCodigoCom(APP + " " + AGENDA);
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andRespond(request -> {
            assertThat(chamar(HttpMethod.DELETE, OCUPACAO, tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);
            return withSuccess("{\"id\":\"" + CAL + "\"}", MediaType.APPLICATION_JSON).createResponse(request);
        });

        assertThat(confirmar(tokenA, "cod-2", state(tokenA)).getStatusCode()).isEqualTo(CREATED);

        assertThat(status(tokenA)).containsEntry("permissaoAgenda", true).containsEntry("janelaOcupacao", null);
    }

    @Test
    void janelaRemovidaEnquantoARodadaGravaNaoDeveDeixarLinhas() {
        conectar(tokenA, APP + " " + AGENDA);
        salvarJanela(tokenA, "18:00", "23:00");
        prepararRodada();
        CountDownLatch travada = new CountDownLatch(1);
        AtomicReference<CompletableFuture<Void>> remocao = new AtomicReference<>();
        GOOGLE.expect(requestTo(startsWith(PRIMARY))).andRespond(request -> {
            // Um DELETE que já travou a conexão mas só faz commit depois: a rodada tem de esperar por ele.
            remocao.set(CompletableFuture.runAsync(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(tx -> {
                        jdbc.update("UPDATE google_calendar_conexao SET ocupacao_inicio = NULL, ocupacao_fim = NULL "
                                + "WHERE usuario_id = ?", usuarioA);
                        travada.countDown();
                        pausar();
                    })));
            aguardar(travada);
            return withSuccess("{\"items\":[" + evento("19:00", "20:00") + "]}", MediaType.APPLICATION_JSON)
                    .createResponse(request);
        });

        syncService.sincronizar(usuarioA);
        remocao.get().join();

        assertThat(linhas(usuarioA)).isZero();
    }

    private static void pausar() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void aguardar(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------- ciclo de vida e LGPD ----------

    @Test
    void exportDeveTrazerAJanelaEAOcupacaoPorDia() {
        ativarComReuniaoDe1h(tokenA);

        Map<String, Object> export = chamar(HttpMethod.GET, "/me/export", tokenA, null).getBody();

        assertThat((Map<String, Object>) export.get("googleCalendar"))
                .containsEntry("janelaOcupacao", Map.of("inicio", "18:00", "fim", "23:00"))
                .containsEntry("ocupacao", List.of(Map.of("data", HOJE.toString(), "minutos", 60)));
    }

    @Test
    void desconectarNaoDeveDeixarLinhaDeOcupacao() {
        ativarComReuniaoDe1h(tokenA);
        UUID conexao = conexaoId(usuarioA);
        esperarRenovacao();
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andRespond(withStatus(HttpStatus.NO_CONTENT));
        esperarRevogacao(HttpStatus.OK);

        assertThat(chamar(HttpMethod.DELETE, "/integracoes/google", tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(linhasDaConexao(conexao)).isZero();
    }

    @Test
    void excluirAContaNaoDeveDeixarLinhaDeOcupacao() {
        ativarComReuniaoDe1h(tokenA);
        UUID conexao = conexaoId(usuarioA);
        esperarRenovacao();
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL)).andRespond(withStatus(HttpStatus.NO_CONTENT));
        esperarRevogacao(HttpStatus.OK);

        assertThat(excluirConta(tokenA, SENHA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(linhasDaConexao(conexao)).isZero();
    }

    // ---------- helpers ----------

    private void trocarCodigoCom(String scope) {
        GOOGLE.expect(requestTo(TOKEN)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"at-1\",\"refresh_token\":\"" + REFRESH + UUID.randomUUID()
                        + "\",\"scope\":\"" + scope + "\"}", MediaType.APPLICATION_JSON));
    }

    private void conectar(String token, String scope) {
        trocarCodigoCom(scope);
        esperarCriacaoDoCalendario();
        assertThat(confirmar(token, "cod", state(token)).getStatusCode()).isEqualTo(CREATED);
        GOOGLE.reset();
    }

    private void prepararRodada() {
        GOOGLE.reset();
        esperarRenovacao();
        GOOGLE.expect(requestTo(startsWith(API + "/calendars/" + CAL + "/events")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
    }

    private static String evento(String inicio, String fim) {
        return "{\"status\":\"confirmed\",\"start\":{\"dateTime\":\"2026-12-01T" + inicio + ":00-03:00\"},"
                + "\"end\":{\"dateTime\":\"2026-12-01T" + fim + ":00-03:00\"}}";
    }

    /** Rodada de leitura do usuário A, o único cuja agenda é lida nestes cenários. */
    private void sincronizarCom(String eventos) {
        prepararRodada();
        GOOGLE.expect(requestTo(startsWith(PRIMARY)))
                .andRespond(withSuccess("{\"items\":[" + eventos + "]}", MediaType.APPLICATION_JSON));
        syncService.sincronizar(usuarioA);
        GOOGLE.verify();
        GOOGLE.reset();
    }

    private void ativarComReuniaoDe1h(String token) {
        conectar(token, APP + " " + AGENDA);
        assertThat(salvarJanela(token, "18:00", "23:00").getStatusCode()).isEqualTo(OK);
        sincronizarCom(evento("19:00", "20:00"));
    }

    private String urlDeInstalar(String token, String query) {
        return chamar(HttpMethod.GET, "/integracoes/google/instalar" + query, token, null).getBody().get("url").toString();
    }

    private ResponseEntity<Map> salvarJanela(String token, String inicio, String fim) {
        return chamar(HttpMethod.PUT, OCUPACAO, token, Map.of("inicio", inicio, "fim", fim));
    }

    private Map<String, Object> status(String token) {
        return chamar(HttpMethod.GET, "/integracoes/google", token, null).getBody();
    }

    private void capacidadeHoje(String token, int horas) {
        assertThat(restTemplate.exchange("/capacidades/overrides", HttpMethod.POST,
                new HttpEntity<>(Map.of("data", HOJE.toString(), "horas", horas), headers(token)), String.class)
                .getStatusCode()).isEqualTo(CREATED);
    }

    private Map<String, Object> resolvidaHoje(String token) {
        List<Map<String, Object>> dias = restTemplate.exchange(
                "/capacidades/resolvida?dataDe=" + HOJE + "&dataAte=" + HOJE, HttpMethod.GET,
                new HttpEntity<>(headers(token)), List.class).getBody();
        return dias.getFirst();
    }

    private Map<String, Object> calendarioHoje(String token) {
        Map<String, Object> calendario = chamar(
                HttpMethod.GET, "/calendario?dataDe=" + HOJE + "&dataAte=" + HOJE, token, null).getBody();
        return ((List<Map<String, Object>>) calendario.get("dias")).getFirst();
    }

    private Map<String, Object> gerarPlano(String token) {
        ResponseEntity<Map> response = chamar(HttpMethod.POST, "/planos/gerar?data=" + HOJE, token, null);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return response.getBody();
    }

    private static int minutosDosBlocos(Map<String, Object> plano) {
        return ((List<Map<String, Object>>) plano.get("blocos")).stream()
                .mapToInt(bloco -> (Integer) bloco.get("duracaoMinutos")).sum();
    }

    private UUID tarefa(UUID usuario) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos, created_at, updated_at, deleted_at)
                VALUES (?, ?, 'T', '', 'MEDIA', NULL, 'PENDENTE', 60, now(), now(), NULL)
                """, id, usuario);
        return id;
    }

    private String refreshCifrado(UUID usuario) {
        return jdbc.queryForObject("SELECT refresh_token_cifrado FROM google_calendar_conexao WHERE usuario_id = ?",
                String.class, usuario);
    }

    private long linhas(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM google_calendar_ocupacao o JOIN google_calendar_conexao c "
                + "ON c.id = o.conexao_id WHERE c.usuario_id = ? AND o.minutos > 0", Long.class, usuario);
    }

    private long minutosGuardados(UUID usuario) {
        return jdbc.queryForObject("SELECT coalesce(sum(o.minutos), 0) FROM google_calendar_ocupacao o "
                + "JOIN google_calendar_conexao c ON c.id = o.conexao_id WHERE c.usuario_id = ?", Long.class, usuario);
    }

    private long linhasDaConexao(UUID conexao) {
        return jdbc.queryForObject("SELECT count(*) FROM google_calendar_ocupacao WHERE conexao_id = ?",
                Long.class, conexao);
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
