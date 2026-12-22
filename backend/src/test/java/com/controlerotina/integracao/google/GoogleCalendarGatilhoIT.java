package com.controlerotina.integracao.google;

import static com.controlerotina.integracao.google.ChaveGoogleTeste.API;
import static com.controlerotina.integracao.google.ChaveGoogleTeste.TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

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

/**
 * Gatilho {@code TarefaAlteradaEvent} -> sincronização com o Google (tarefas 5.2 e 5.3), com banco real e o
 * Google simulado. O executor roda a tarefa em outra thread e espera o fim (join), então o resultado é determinístico.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureTestRestTemplate
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class GoogleCalendarGatilhoIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final String CAL = "cal-dedicado";
    private static final String REFRESH = "1//refresh-token-secreto";
    private static final String PRAZO = "2026-12-10T15:00:00Z";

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
        registry.add("app.google.revoke-url", () -> ChaveGoogleTeste.REVOKE);
        registry.add("app.google.calendar-api-url", () -> API);
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        RestClient.Builder googleBuilder() {
            return BUILDER;
        }

        @Bean(name = "googleSyncExecutor")
        Executor googleSyncExecutor() {
            // Outra thread (como em produção, sem a transação já commitada da requisição), mas esperada com join.
            return r -> {
                Thread t = new Thread(r, "google-sync-teste");
                t.start();
                try {
                    t.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
        }

        @Bean
        @Primary
        Clock relogio() {
            return new Relogio();
        }
    }

    static class Relogio extends Clock {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(AGORA, zone);
        }

        @Override
        public Instant instant() {
            return AGORA;
        }
    }

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    private final TokenCifrador cifrador = new TokenCifrador(ChaveGoogleTeste.CHAVE);
    @Autowired com.controlerotina.integracao.google.service.GoogleCalendarSyncService sync;

    private String token;
    private UUID usuario;

    @BeforeEach
    void setUp() {
        GOOGLE.reset();
        token = cadastrarELogar("g-gat-" + UUID.randomUUID() + "@email.com");
        usuario = UUID.fromString(chamar(HttpMethod.GET, "/me", null).getBody().get("id").toString());
    }

    // ---------- feliz ----------

    @Test
    void criarTarefaComPrazoComConexaoAtivaDeveCriarEventoEVinculoDepoisDoCommit() {
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.summary").value("Pagar boleto"))
                .andExpect(jsonPath("$.start.date").value("2026-12-10"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        ResponseEntity<Map> criada = criarTarefa("Pagar boleto", PRAZO);

        assertThat(criada.getStatusCode()).isEqualTo(CREATED);
        GOOGLE.verify();
        assertThat(vinculos(UUID.fromString(criada.getBody().get("id").toString()))).isEqualTo(1);
    }

    @Test
    void cicloCompletoDeveAtualizarOPrazoEApagarAoConcluirEAoExcluir() {
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        String id = criarTarefa("Ciclo", PRAZO).getBody().get("id").toString();
        GOOGLE.verify();

        // muda o prazo: o mesmo evento é atualizado (PUT)
        GOOGLE.reset();
        esperarRodada(listaCom(id, "2026-12-10", "Ciclo"));
        String evento = id.replace("-", "");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events/" + evento)).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.start.date").value("2026-12-12"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThat(chamar(HttpMethod.PATCH, "/tarefas/" + id, Map.of("prazo", "2026-12-12T15:00:00Z")).getStatusCode())
                .isEqualTo(OK);
        GOOGLE.verify();
        assertThat(jdbc.queryForObject("SELECT data_dia::text FROM google_calendar_evento WHERE tarefa_id = ?::uuid",
                String.class, id)).isEqualTo("2026-12-12");

        // conclui: o evento e o vínculo somem
        GOOGLE.reset();
        esperarRodada(listaCom(id, "2026-12-12", "Ciclo"));
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events/" + evento)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        assertThat(chamar(HttpMethod.PATCH, "/tarefas/" + id, Map.of("status", "FINALIZADA")).getStatusCode())
                .isEqualTo(OK);
        GOOGLE.verify();
        assertThat(vinculos(UUID.fromString(id))).isZero();
    }

    // ---------- anomalias ----------

    @Test
    void semConexaoNaoDeveChamarOGoogle() {
        ResponseEntity<Map> criada = criarTarefa("Sem conexão", PRAZO);

        assertThat(criada.getStatusCode()).isEqualTo(CREATED);
        GOOGLE.verify();
        assertThat(vinculos(UUID.fromString(criada.getBody().get("id").toString()))).isZero();
    }

    @Test
    void rollbackDaTransacaoNaoDeveDisparNada() {
        conectar("ATIVA");

        ResponseEntity<Map> recusada = criarTarefa("No passado", "2026-11-01T15:00:00Z");

        assertThat(recusada.getStatusCode()).isEqualTo(BAD_REQUEST);
        GOOGLE.verify();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ?", Long.class, usuario)).isZero();
    }

    @Test
    void googleForaDoArAoCriarDeveDevolver201ETarefaExistir(CapturedOutput saida) {
        conectar("ATIVA");
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        ResponseEntity<Map> criada = criarTarefa("Google caiu", PRAZO);

        assertThat(criada.getStatusCode()).isEqualTo(CREATED);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE id = ?::uuid", Long.class,
                criada.getBody().get("id").toString())).isEqualTo(1);
        assertThat(saida.getAll()).doesNotContain(REFRESH);
    }

    @Test
    void tarefaSemPrazoNaoDeveCriarEvento() {
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");

        ResponseEntity<Map> criada = criarTarefa("Sem prazo", null);

        assertThat(criada.getStatusCode()).isEqualTo(CREATED);
        GOOGLE.verify();
        assertThat(vinculos(UUID.fromString(criada.getBody().get("id").toString()))).isZero();
    }

    // ---------- erros ----------

    @Test
    void google503NoGatilhoDeveSerLogadoSemAfetarAResposta(CapturedOutput saida) {
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        ResponseEntity<Map> criada = criarTarefa("503", PRAZO);

        assertThat(criada.getStatusCode()).isEqualTo(CREATED);
        assertThat(saida.getAll()).contains("Google indisponível").doesNotContain(REFRESH);
        assertThat(vinculos(UUID.fromString(criada.getBody().get("id").toString()))).isZero();
        assertThat(situacao()).isEqualTo("ATIVA");
    }

    @Test
    void conexaoRevogadaNaoDeveChamarOGoogle() {
        conectar("REVOGADA");

        ResponseEntity<Map> criada = criarTarefa("Revogada", PRAZO);

        assertThat(criada.getStatusCode()).isEqualTo(CREATED);
        GOOGLE.verify();
    }

    @Test
    void invalidGrantNoGatilhoDeveMarcarRevogadaSemAfetarAResposta() {
        conectar("ATIVA");
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"invalid_grant\"}"));

        assertThat(criarTarefa("Perdeu o acesso", PRAZO).getStatusCode()).isEqualTo(CREATED);

        assertThat(situacao()).isEqualTo("REVOGADA");
        assertThat(jdbc.queryForObject("SELECT sincronizando_ate FROM google_calendar_conexao WHERE usuario_id = ?",
                java.sql.Timestamp.class, usuario)).isNull();
    }

    @Test
    void excluirTarefaDeveApagarOEventoDepoisDoCommit() {
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        String id = criarTarefa("Excluir", PRAZO).getBody().get("id").toString();
        GOOGLE.reset();
        esperarRodada(listaCom(id, "2026-12-10", "Excluir"));
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events/" + id.replace("-", "")))
                .andExpect(method(HttpMethod.DELETE)).andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThat(chamar(HttpMethod.DELETE, "/tarefas/" + id, null).getStatusCode()).isEqualTo(NO_CONTENT);

        GOOGLE.verify();
        assertThat(vinculos(UUID.fromString(id))).isZero();
    }

    @Test
    void excluirERestaurarDeveApagarEDepoisRecriarOEventoNaDataDoPrazo() {
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        String id = criarTarefa("Volta", PRAZO).getBody().get("id").toString();
        GOOGLE.reset();
        esperarRodada(listaCom(id, "2026-12-10", "Volta"));
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events/" + id.replace("-", "")))
                .andExpect(method(HttpMethod.DELETE)).andRespond(withStatus(HttpStatus.NO_CONTENT));
        assertThat(chamar(HttpMethod.DELETE, "/tarefas/" + id, null).getStatusCode()).isEqualTo(NO_CONTENT);
        GOOGLE.verify();
        assertThat(vinculos(UUID.fromString(id))).isZero();

        GOOGLE.reset();
        esperarRodada("{\"items\":[]}");
        GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.summary").value("Volta"))
                .andExpect(jsonPath("$.start.date").value("2026-12-10"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThat(chamar(HttpMethod.POST, "/tarefas/" + id + "/restore", null).getStatusCode()).isEqualTo(OK);

        GOOGLE.verify();
        assertThat(vinculos(UUID.fromString(id))).isEqualTo(1);
    }

    // ---------- carga inicial ----------

    @Test
    void cargaInicialDeveCriarEventoSoParaAsTresElegiveisEIgnorarAFinalizada() {
        criarTarefa("T1", PRAZO);
        criarTarefa("T2", PRAZO);
        criarTarefa("T3", PRAZO);
        String finalizada = criarTarefa("T4", PRAZO).getBody().get("id").toString();
        assertThat(chamar(HttpMethod.PATCH, "/tarefas/" + finalizada, Map.of("status", "FINALIZADA")).getStatusCode())
                .isEqualTo(OK);
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");
        for (int i = 0; i < 3; i++) {
            GOOGLE.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        }

        sync.agendarCargaInicial(usuario);

        GOOGLE.verify();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM google_calendar_evento e JOIN google_calendar_conexao c ON c.id = e.conexao_id
                WHERE c.usuario_id = ?""", Long.class, usuario)).isEqualTo(3);
        assertThat(vinculos(UUID.fromString(finalizada))).isZero();
    }

    @Test
    void cargaInicialSemTarefasElegiveisNaoDeveFazerChamadaDeEvento() {
        conectar("ATIVA");
        esperarRodada("{\"items\":[]}");

        sync.agendarCargaInicial(usuario);

        GOOGLE.verify();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM google_calendar_evento e JOIN google_calendar_conexao c ON c.id = e.conexao_id
                WHERE c.usuario_id = ?""", Long.class, usuario)).isZero();
    }

    // ---------- apoio ----------

    private void esperarRodada(String listaJson) {
        GOOGLE.expect(requestTo(TOKEN)).andRespond(withSuccess("{\"access_token\":\"at-1\"}", MediaType.APPLICATION_JSON));
        GOOGLE.expect(requestTo(startsWith(API + "/calendars/" + CAL + "/events?"))).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(listaJson, MediaType.APPLICATION_JSON));
    }

    private static String listaCom(String tarefaId, String dia, String titulo) {
        return "{\"items\":[{\"status\":\"confirmed\",\"summary\":\"" + titulo + "\",\"start\":{\"date\":\"" + dia
                + "\"},\"extendedProperties\":{\"private\":{\"tarefaId\":\"" + tarefaId + "\"}}}]}";
    }

    private void conectar(String situacao) {
        jdbc.update("""
                INSERT INTO google_calendar_conexao (id, usuario_id, calendar_id, refresh_token_cifrado, situacao, created_at)
                VALUES (?, ?, ?, ?, ?, now())
                """, UUID.randomUUID(), usuario, CAL, cifrador.cifrar(REFRESH), situacao);
    }

    private String situacao() {
        return jdbc.queryForObject("SELECT situacao FROM google_calendar_conexao WHERE usuario_id = ?", String.class, usuario);
    }

    private long vinculos(UUID tarefa) {
        return jdbc.queryForObject("SELECT count(*) FROM google_calendar_evento WHERE tarefa_id = ?", Long.class, tarefa);
    }

    private ResponseEntity<Map> criarTarefa(String titulo, String prazo) {
        Map<String, Object> corpo = new java.util.HashMap<>();
        corpo.put("titulo", titulo);
        if (prazo != null) {
            corpo.put("prazo", prazo);
        }
        return chamar(HttpMethod.POST, "/tarefas", corpo);
    }

    private ResponseEntity<Map> chamar(HttpMethod method, String path, Object corpo) {
        return restTemplate.exchange(path, method, new HttpEntity<>(corpo, headers(token)), Map.class);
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

    private static HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }
}
