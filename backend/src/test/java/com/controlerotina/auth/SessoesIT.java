package com.controlerotina.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.service.RefreshTokenService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class SessoesIT {

    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RefreshTokenService refreshTokenService;

    @Autowired
    PlatformTransactionManager transactionManager;

    private String emailA;
    private String emailB;

    @BeforeEach
    void cadastrar() {
        emailA = "sess-a-" + UUID.randomUUID() + "@email.com";
        emailB = "sess-b-" + UUID.randomUUID() + "@email.com";
        cadastrar(emailA);
        cadastrar(emailB);
    }

    @Test
    void deveListarSessaoAtualComDispositivoDoUserAgent() {
        Sessao a = login(emailA, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36", null);

        ResponseEntity<List> lista = listar(a);

        assertThat(lista.getStatusCode()).isEqualTo(OK);
        assertThat(lista.getBody()).hasSize(1);
        Map<?, ?> item = (Map<?, ?>) lista.getBody().get(0);
        assertThat(item.get("atual")).isEqualTo(true);
        assertThat(item.get("dispositivo")).isEqualTo("Chrome no Windows");
        assertThat(item.get("id")).isNotNull();
        assertThat(item.get("iniciadaEm")).isNotNull();
        assertThat(item.containsKey("ip")).isFalse();
    }

    @Test
    void rotacaoDevePreservarSessaoIdEInicio() {
        Sessao a = login(emailA, null, "android/0.1.0");
        UUID sessaoId = jdbc.queryForObject(
                "select sessao_id from refresh_token where usuario_id = (select id from usuario where email = ?) and revoked_at is null",
                UUID.class, emailA);
        Timestamp inicio = jdbc.queryForObject(
                "select sessao_iniciada_em from refresh_token where sessao_id = ? and revoked_at is null",
                Timestamp.class, sessaoId);

        Sessao renovada = refresh(a);

        UUID depois = jdbc.queryForObject(
                "select sessao_id from refresh_token where usuario_id = (select id from usuario where email = ?) and revoked_at is null",
                UUID.class, emailA);
        Timestamp inicioDepois = jdbc.queryForObject(
                "select sessao_iniciada_em from refresh_token where sessao_id = ? and revoked_at is null",
                Timestamp.class, depois);
        assertThat(depois).isEqualTo(sessaoId);
        assertThat(inicioDepois).isEqualTo(inicio);
        assertThat(listar(renovada).getBody()).hasSize(1);
        assertThat(((Map<?, ?>) listar(renovada).getBody().get(0)).get("dispositivo")).isEqualTo("App Android");
    }

    @Test
    void deveEncerrarOutraSessaoEFalharRefreshDelaSemDerrubarAAtual() {
        Sessao atual = login(emailA, null, null);
        Sessao outra = login(emailA, null, null);
        UUID idOutra = idDaSessao(outra.cookie);

        ResponseEntity<Void> revogar = restTemplate.exchange(
                "/auth/sessoes/" + idOutra, HttpMethod.DELETE, autenticado(atual), Void.class);

        assertThat(revogar.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(refreshBruto(outra.cookie).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(refreshBruto(atual.cookie).getStatusCode()).isEqualTo(OK);
        assertThat(listar(atual).getBody()).hasSize(1);
    }

    @Test
    void deveRetornar404AoRevogarSessaoDeOutroUsuarioSemAlterar() {
        Sessao a = login(emailA, null, null);
        Sessao b = login(emailB, null, null);
        UUID idB = idDaSessao(b.cookie);

        ResponseEntity<Map> resposta = restTemplate.exchange(
                "/auth/sessoes/" + idB, HttpMethod.DELETE, autenticado(a), Map.class);

        assertThat(resposta.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(resposta.getBody().get("title")).isEqualTo("Sessão não encontrada");
        assertThat(refreshBruto(b.cookie).getStatusCode()).isEqualTo(OK);
        Integer ativosB = jdbc.queryForObject(
                "select count(*) from refresh_token where usuario_id = (select id from usuario where email = ?) and revoked_at is null",
                Integer.class, emailB);
        assertThat(ativosB).isEqualTo(1);
    }

    @Test
    void deveRetornar404ParaSessaoInexistente() {
        Sessao a = login(emailA, null, null);

        ResponseEntity<Map> resposta = restTemplate.exchange(
                "/auth/sessoes/" + UUID.randomUUID(), HttpMethod.DELETE, autenticado(a), Map.class);

        assertThat(resposta.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(resposta.getBody().get("title")).isEqualTo("Sessão não encontrada");
        assertThat(listar(a).getBody()).hasSize(1);
    }

    @Test
    void deveSerIdempotenteAoEncerrarSessaoJaEncerrada() {
        Sessao atual = login(emailA, null, null);
        Sessao outra = login(emailA, null, null);
        UUID idOutra = idDaSessao(outra.cookie);
        restTemplate.exchange("/auth/sessoes/" + idOutra, HttpMethod.DELETE, autenticado(atual), Void.class);

        ResponseEntity<Void> segunda = restTemplate.exchange(
                "/auth/sessoes/" + idOutra, HttpMethod.DELETE, autenticado(atual), Void.class);

        assertThat(segunda.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(refreshBruto(atual.cookie).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void revogarOutrasDevePreservarAtualEAgenteMcp() {
        Sessao atual = login(emailA, null, null);
        login(emailA, null, null);
        String cookieAgente = conectarAgente(atual.access);

        ResponseEntity<Void> resposta = restTemplate.exchange(
                "/auth/sessoes/revogar-outras", HttpMethod.POST, autenticado(atual), Void.class);

        assertThat(resposta.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(listar(atual).getBody()).hasSize(1);
        assertThat(((Map<?, ?>) listar(atual).getBody().get(0)).get("atual")).isEqualTo(true);
        assertThat(refreshBruto(atual.cookie).getStatusCode()).isEqualTo(OK);
        assertThat(refreshBruto(cookieAgente).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void revogarOutrasSemCookieNaoDeveRevogarNada() {
        Sessao atual = login(emailA, null, null);
        Sessao outra = login(emailA, null, null);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(atual.access);

        ResponseEntity<Map> resposta = restTemplate.exchange(
                "/auth/sessoes/revogar-outras", HttpMethod.POST, new HttpEntity<>(headers), Map.class);

        assertThat(resposta.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(resposta.getBody().get("title")).isEqualTo("Sessão atual não identificada");
        assertThat(refreshBruto(outra.cookie).getStatusCode()).isEqualTo(OK);
        assertThat(refreshBruto(atual.cookie).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void refreshAposRevogacaoManualNaoDeveDerrubarOutraSessao() {
        Sessao atual = login(emailA, null, null);
        Sessao outra = login(emailA, null, null);
        UUID idOutra = idDaSessao(outra.cookie);
        restTemplate.exchange("/auth/sessoes/" + idOutra, HttpMethod.DELETE, autenticado(atual), Void.class);

        assertThat(refreshBruto(outra.cookie).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(refreshBruto(atual.cookie).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void refreshDeTokenAnteriorAposRevogacaoManualNaoDeveDerrubarFamilia() {
        Sessao atual = login(emailA, null, null);
        Sessao outra = login(emailA, null, null);
        String cookieAntigo = outra.cookie;
        Sessao outraRenovada = refresh(outra);
        UUID idOutra = idDaSessao(outraRenovada.cookie);
        restTemplate.exchange("/auth/sessoes/" + idOutra, HttpMethod.DELETE, autenticado(atual), Void.class);

        assertThat(refreshBruto(cookieAntigo).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(refreshBruto(atual.cookie).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void reusoVerdadeiroContinuaDerrubandoAFamilia() {
        Sessao a = login(emailA, null, null);
        String antigo = a.cookie;
        Sessao novo = refresh(a);
        jdbc.update("""
                update refresh_token set created_at = created_at - interval '30 seconds',
                    revoked_at = revoked_at - interval '30 seconds'
                where usuario_id = (select id from usuario where email = ?)
                """, emailA);

        assertThat(refreshBruto(antigo).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(refreshBruto(novo.cookie).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void trocaDeSenhaDeveEncerrarTodasAsSessoes() {
        Sessao a = login(emailA, null, null);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(a.access);
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<Map> put = restTemplate.exchange("/me", HttpMethod.PUT,
                new HttpEntity<>(Map.of("senhaAtual", SENHA, "novaSenha", "Nova@12345"), headers), Map.class);

        assertThat(put.getStatusCode()).isEqualTo(OK);
        assertThat(refreshBruto(a.cookie).getStatusCode()).isEqualTo(UNAUTHORIZED);
        String motivo = jdbc.queryForObject(
                "select motivo_revogacao from refresh_token where token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')",
                String.class, a.cookie);
        assertThat(motivo).isEqualTo("SENHA");
    }

    @Test
    void tokenMcpDeveReceber403NasRotasDeSessao() {
        Sessao a = login(emailA, null, null);
        String[] agente = conectarAgenteComAccess(a.access);

        ResponseEntity<Map> lista = restTemplate.exchange(
                "/auth/sessoes", HttpMethod.GET, bearer(agente[0]), Map.class);
        ResponseEntity<Map> revogar = restTemplate.exchange(
                "/auth/sessoes/" + UUID.randomUUID(), HttpMethod.DELETE, bearer(agente[0]), Map.class);
        ResponseEntity<Map> outras = restTemplate.exchange(
                "/auth/sessoes/revogar-outras", HttpMethod.POST, bearer(agente[0]), Map.class);

        assertThat(lista.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(lista.getBody().get("title")).isEqualTo("Agente sem permissão");
        assertThat(revogar.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(outras.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(listar(a).getBody()).hasSize(1);
    }

    @Test
    void deveRetornar401SemAutenticacao() {
        ResponseEntity<Map> lista = restTemplate.getForEntity("/auth/sessoes", Map.class);
        ResponseEntity<Map> revogar = restTemplate.exchange(
                "/auth/sessoes/" + UUID.randomUUID(), HttpMethod.DELETE, HttpEntity.EMPTY, Map.class);

        assertThat(lista.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(lista.getBody().get("title")).isEqualTo("Não autorizado");
        assertThat(revogar.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void xClienteInvalidoOuLongoNaoDeveQuebrarLoginNemGravarValorBruto() {
        Sessao invalido = login(emailA, "Mozilla/5.0 (Windows NT 10.0) Chrome/120.0.0.0 Safari/537.36", "ios/1");
        assertThat(((Map<?, ?>) listar(invalido).getBody().get(0)).get("dispositivo")).isEqualTo("Chrome no Windows");

        Sessao longo = login(emailA, null, "android/" + "x".repeat(80));
        Object dispositivo = ((Map<?, ?>) listar(longo).getBody().stream()
                .filter(i -> Boolean.TRUE.equals(((Map<?, ?>) i).get("atual")))
                .findFirst().orElseThrow()).get("dispositivo");
        assertThat(dispositivo).isNull();
    }

    @Test
    void listaNaoDeveIncluirAgenteMcp() {
        Sessao a = login(emailA, null, null);
        conectarAgente(a.access);

        ResponseEntity<List> lista = listar(a);

        assertThat(lista.getBody()).hasSize(1);
    }

    @Test
    void deveRetornar404AoTentarEncerrarAgenteMcpPelaRotaDeSessoes() {
        Sessao a = login(emailA, null, null);
        String cookieAgente = conectarAgente(a.access);
        UUID agenteId = jdbc.queryForObject(
                "select agente_id from refresh_token where token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')",
                UUID.class, cookieAgente);

        ResponseEntity<Map> revogar = restTemplate.exchange(
                "/auth/sessoes/" + agenteId, HttpMethod.DELETE, autenticado(a), Map.class);

        assertThat(revogar.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(revogar.getBody().get("title")).isEqualTo("Sessão não encontrada");
        assertThat(refreshBruto(cookieAgente).getStatusCode()).isEqualTo(OK);
        assertThat(listar(a).getBody()).hasSize(1);
        Integer ativos = jdbc.queryForObject(
                "select count(*) from refresh_token where agente_id = ? and revoked_at is null",
                Integer.class, agenteId);
        assertThat(ativos).isEqualTo(1);
        String motivo = jdbc.queryForObject(
                "select motivo_revogacao from refresh_token where agente_id = ? and revoked_at is null",
                String.class, agenteId);
        assertThat(motivo).isNull();
    }

    @Test
    void cookieDeOutroUsuarioNaoDeveMarcarAtualNemRevogarOutras() {
        Sessao a = login(emailA, null, null);
        Sessao outraA = login(emailA, null, null);
        Sessao b = login(emailB, null, null);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(a.access);
        headers.add(HttpHeaders.COOKIE, "refresh_token=" + b.cookie);

        ResponseEntity<List> lista = restTemplate.exchange(
                "/auth/sessoes", HttpMethod.GET, new HttpEntity<>(headers), List.class);
        ResponseEntity<Map> revogar = restTemplate.exchange(
                "/auth/sessoes/revogar-outras", HttpMethod.POST, new HttpEntity<>(headers), Map.class);

        assertThat(lista.getStatusCode()).isEqualTo(OK);
        assertThat(lista.getBody()).hasSize(2);
        assertThat(lista.getBody()).allSatisfy(item ->
                assertThat(((Map<?, ?>) item).get("atual")).isEqualTo(false));
        assertThat(revogar.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(revogar.getBody().get("title")).isEqualTo("Sessão atual não identificada");
        Integer ativosA = jdbc.queryForObject(
                "select count(*) from refresh_token where usuario_id = (select id from usuario where email = ?) and revoked_at is null and origem = 'WEB'",
                Integer.class, emailA);
        Integer ativosB = jdbc.queryForObject(
                "select count(*) from refresh_token where usuario_id = (select id from usuario where email = ?) and revoked_at is null and origem = 'WEB'",
                Integer.class, emailB);
        assertThat(ativosA).isEqualTo(2);
        assertThat(ativosB).isEqualTo(1);
        assertThat(refreshBruto(a.cookie).getStatusCode()).isEqualTo(OK);
        assertThat(refreshBruto(outraA.cookie).getStatusCode()).isEqualTo(OK);
        assertThat(refreshBruto(b.cookie).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void logoutComTokenJaRotacionadoNaoDeveSobrescreverMotivoEDeveEncerrarACadeia() {
        Sessao inicial = login(emailA, null, null);
        Sessao renovada = refresh(inicial);

        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, "refresh_token=" + inicial.cookie);
        ResponseEntity<Void> logout = restTemplate.exchange(
                "/auth/logout", HttpMethod.POST, new HttpEntity<>(headers), Void.class);

        assertThat(logout.getStatusCode().value()).isIn(200, 204);
        String motivoAntigo = jdbc.queryForObject(
                "select motivo_revogacao from refresh_token where token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')",
                String.class, inicial.cookie);
        assertThat(motivoAntigo).isEqualTo("ROTACAO");
        assertThat(refreshBruto(renovada.cookie).getStatusCode()).isEqualTo(UNAUTHORIZED);
        Integer ativos = jdbc.queryForObject(
                "select count(*) from refresh_token where sessao_id = ? and revoked_at is null",
                Integer.class, idDaSessao(inicial.cookie));
        assertThat(ativos).isZero();
    }

    @Test
    void tokenAtivoSemSessaoIdDeveReceberAtribuicaoPreguicosaNaLista() {
        Sessao a = login(emailA, null, null);
        UUID usuarioId = jdbc.queryForObject("select id from usuario where email = ?", UUID.class, emailA);
        UUID tokenId = UUID.randomUUID();
        jdbc.update("""
                insert into refresh_token (id, usuario_id, token_hash, expires_at, created_at)
                values (?, ?, ?, ?, ?)
                """, tokenId, usuarioId, "d".repeat(64),
                Timestamp.from(Instant.now().plus(1, ChronoUnit.DAYS)),
                Timestamp.from(Instant.now()));

        ResponseEntity<List> lista = listar(a);

        assertThat(lista.getBody()).hasSize(2);
        UUID sessao = jdbc.queryForObject("select sessao_id from refresh_token where id = ?", UUID.class, tokenId);
        assertThat(sessao).isNotNull();
    }

    @Test
    void revogarDuranteRotacaoNaoDeveDeixarTokenAtivoDaSessao() throws Exception {
        Sessao atual = login(emailA, null, null);
        Sessao outra = login(emailA, null, null);
        UUID sessaoId = idDaSessao(outra.cookie);
        UUID usuarioId = jdbc.queryForObject("select id from usuario where email = ?", UUID.class, emailA);
        CountDownLatch rotacionou = new CountDownLatch(1);
        CountDownLatch podeCommitar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> rotacao = pool.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(st -> {
                refreshTokenService.rotacionar(outra.cookie);
                rotacionou.countDown();
                try {
                    podeCommitar.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(rotacionou.await(30, TimeUnit.SECONDS)).isTrue();
            Future<?> revogacao = pool.submit(() -> refreshTokenService.revogarSessao(usuarioId, sessaoId));
            aguardarBloqueioNoBanco();
            podeCommitar.countDown();
            rotacao.get(30, TimeUnit.SECONDS);
            revogacao.get(30, TimeUnit.SECONDS);
        } finally {
            podeCommitar.countDown();
            pool.shutdownNow();
        }

        Integer ativos = jdbc.queryForObject(
                "select count(*) from refresh_token where sessao_id = ? and revoked_at is null",
                Integer.class, sessaoId);
        assertThat(ativos).isZero();
        assertThat(refreshBruto(atual.cookie).getStatusCode()).isEqualTo(OK);
    }

    private void cadastrar(String email) {
        assertThat(restTemplate.postForEntity("/usuarios", json(Map.of(
                "nome", "Usuario Teste", "email", email, "senha", SENHA)), Map.class).getStatusCode())
                .isEqualTo(CREATED);
    }

    private Sessao login(String email, String userAgent, String cliente) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (userAgent != null) {
            headers.add(HttpHeaders.USER_AGENT, userAgent);
        }
        if (cliente != null) {
            headers.add("X-Cliente", cliente);
        }
        ResponseEntity<Map> login = restTemplate.postForEntity(
                "/auth/login", new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return new Sessao(login.getBody().get("accessToken").toString(), cookie(login));
    }

    private Sessao refresh(Sessao sessao) {
        ResponseEntity<Map> resposta = refreshBruto(sessao.cookie);
        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        return new Sessao(resposta.getBody().get("accessToken").toString(), cookie(resposta));
    }

    private ResponseEntity<Map> refreshBruto(String cookie) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, "refresh_token=" + cookie);
        return restTemplate.exchange("/auth/refresh", HttpMethod.POST, new HttpEntity<>(null, headers), Map.class);
    }

    private ResponseEntity<List> listar(Sessao sessao) {
        return restTemplate.exchange("/auth/sessoes", HttpMethod.GET, autenticado(sessao), List.class);
    }

    private HttpEntity<Void> autenticado(Sessao sessao) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(sessao.access);
        headers.add(HttpHeaders.COOKIE, "refresh_token=" + sessao.cookie);
        return new HttpEntity<>(headers);
    }

    private HttpEntity<Void> bearer(String access) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(access);
        return new HttpEntity<>(headers);
    }

    private UUID idDaSessao(String cookie) {
        return jdbc.queryForObject(
                "select sessao_id from refresh_token where token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')",
                UUID.class, cookie);
    }

    private String conectarAgente(String access) {
        return conectarAgenteComAccess(access)[1];
    }

    private String[] conectarAgenteComAccess(String access) {
        ResponseEntity<Map> codigo = restTemplate.exchange("/auth/dispositivo/codigo", HttpMethod.POST,
                json(Map.of("rotulo", "Linux, Cursor")), Map.class);
        String userCode = codigo.getBody().get("userCode").toString();
        String deviceCode = codigo.getBody().get("deviceCode").toString();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(access);
        restTemplate.exchange("/auth/dispositivo/autorizacoes/" + userCode + "/aprovar",
                HttpMethod.POST, new HttpEntity<>(headers), Void.class);
        ResponseEntity<Map> token = restTemplate.exchange("/auth/dispositivo/token", HttpMethod.POST,
                json(Map.of("deviceCode", deviceCode)), Map.class);
        assertThat(token.getStatusCode()).isEqualTo(OK);
        return new String[] {token.getBody().get("accessToken").toString(), cookie(token)};
    }

    private void aguardarBloqueioNoBanco() throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            Integer esperando = jdbc.queryForObject(
                    "select count(*) from pg_stat_activity where wait_event_type = 'Lock' and datname = current_database()",
                    Integer.class);
            if (esperando != null && esperando > 0) {
                return;
            }
            Thread.sleep(50);
        }
    }

    private static HttpEntity<Map<String, ?>> json(Map<String, ?> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private static String cookie(ResponseEntity<?> response) {
        String setCookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        String value = setCookie.substring("refresh_token=".length());
        int end = value.indexOf(';');
        return end >= 0 ? value.substring(0, end) : value;
    }

    private record Sessao(String access, String cookie) {
    }
}
