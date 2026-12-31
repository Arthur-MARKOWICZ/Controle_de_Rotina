package com.controlerotina.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.GONE;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.service.DispositivoService;
import com.controlerotina.auth.service.RefreshTokenService;

/**
 * Fluxo de código de dispositivo (/auth/dispositivo/...). Contrato esperado: ver design.md da change
 * mcp-autorizacao-por-codigo. Tabela: autorizacao_dispositivo (device_code_hash, user_code_hash, rotulo,
 * status, usuario_id, expires_at, ultima_consulta_em, created_at).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class DispositivoIT {

    private static final String SENHA = "Senha@123";
    private static final Instant AGORA = Instant.parse("2026-12-21T15:00:00Z");
    private static final String BASE = "/auth/dispositivo";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class RelogioConfig {
        @Bean
        @Primary
        RelogioAjustavel relogioAjustavel() {
            return new RelogioAjustavel(AGORA);
        }
    }

    /** Clock fixo que o teste avança (expiração e intervalo de polling). */
    static class RelogioAjustavel extends Clock {
        private volatile Instant agora;

        RelogioAjustavel(Instant agora) {
            this.agora = agora;
        }

        void definir(Instant novo) {
            this.agora = novo;
        }

        void avancar(Duration d) {
            this.agora = agora.plus(d);
        }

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
    @Autowired RelogioAjustavel relogio;
    @Autowired DispositivoService dispositivoService;
    @Autowired RefreshTokenService refreshTokenService;
    @Autowired PlatformTransactionManager transactionManager;

    private String emailA;
    private String emailB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setUp() {
        relogio.definir(AGORA);
        emailA = "disp-a-" + UUID.randomUUID() + "@email.com";
        emailB = "disp-b-" + UUID.randomUUID() + "@email.com";
        tokenA = cadastrarELogar(emailA);
        tokenB = cadastrarELogar(emailB);
    }

    // ---------- emissão do código ----------

    @Test
    void deveEmitirCodigoComPrazosEUserCodeLegivelSemDevolverSessao() {
        ResponseEntity<Map> r = pedirCodigo("Linux, Cursor");

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody().get("deviceCode").toString()).isNotBlank();
        assertThat(r.getBody().get("userCode").toString()).matches("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{4}-[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{4}");
        assertThat(r.getBody().get("expiraEmSegundos")).isEqualTo(600);
        assertThat(r.getBody().get("intervaloSegundos")).isEqualTo(5);
        assertThat(r.getBody()).doesNotContainKeys("accessToken", "refreshToken");
        assertThat(r.getHeaders().get(HttpHeaders.SET_COOKIE)).isNullOrEmpty();
    }

    @Test
    void deveGuardarSomenteHashDosCodigos() {
        Map<?, ?> corpo = pedirCodigo("Linux").getBody();

        Integer emClaro = jdbc.queryForObject(
                "select count(*) from autorizacao_dispositivo where device_code_hash = ? or user_code_hash = ?",
                Integer.class, corpo.get("deviceCode"), corpo.get("userCode"));
        assertThat(emClaro).isZero();
    }

    @Test
    void deveAceitarPedidoSemCorpoEListarAgenteComoAgenteMcp() {
        ResponseEntity<Map> r = restTemplate.exchange(BASE + "/codigo", HttpMethod.POST,
                new HttpEntity<>(headers(null)), Map.class);
        assertThat(r.getStatusCode()).isEqualTo(OK);

        aprovar(tokenA, r.getBody().get("userCode").toString());
        assertThat(trocar(r.getBody().get("deviceCode").toString()).getStatusCode()).isEqualTo(OK);

        assertThat(listarAgentes(tokenA)).extracting(a -> a.get("rotulo")).containsExactly("Agente MCP");
    }

    @Test
    void deveUsarRotuloPadraoQuandoEmBrancoEAparar() {
        Map<?, ?> branco = pedirCodigo("   ").getBody();
        aprovar(tokenA, branco.get("userCode").toString());
        trocar(branco.get("deviceCode").toString());
        Map<?, ?> aparado = pedirCodigo("  Mac, Claude  ").getBody();
        aprovar(tokenA, aparado.get("userCode").toString());
        trocar(aparado.get("deviceCode").toString());

        assertThat(listarAgentes(tokenA)).extracting(a -> a.get("rotulo"))
                .containsExactlyInAnyOrder("Agente MCP", "Mac, Claude");
    }

    @Test
    void deveRetornar400ComTituloRotuloInvalidoQuandoRotuloTem61Caracteres() {
        Integer antes = jdbc.queryForObject("select count(*) from autorizacao_dispositivo", Integer.class);

        ResponseEntity<Map> r = pedirCodigo("x".repeat(61));

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody().get("title")).isEqualTo("Rótulo inválido");
        assertThat(jdbc.queryForObject("select count(*) from autorizacao_dispositivo", Integer.class)).isEqualTo(antes);
    }

    @Test
    void deveAceitarRotuloDeExatos60Caracteres() {
        assertThat(pedirCodigo("x".repeat(60)).getStatusCode()).isEqualTo(OK);
    }

    // ---------- consulta ----------

    @Test
    void deveConsultarCodigoPendenteSemDiferenciarMaiusculasNemHifen() {
        Map<?, ?> c = pedirCodigo("Linux, Cursor").getBody();
        String semHifenMinusculo = c.get("userCode").toString().replace("-", "").toLowerCase();

        ResponseEntity<Map> r = chamar(HttpMethod.GET, BASE + "/autorizacoes/" + semHifenMinusculo, tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody()).containsEntry("rotulo", "Linux, Cursor").containsEntry("status", "PENDENTE");
        assertThat(r.getBody()).containsKey("expiraEm");
    }

    @Test
    void deveRetornar404CodigoNaoEncontradoQuandoCodigoNaoExiste() {
        ResponseEntity<Map> r = chamar(HttpMethod.GET, BASE + "/autorizacoes/ZZZZ-ZZZZ", tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Código não encontrado");
    }

    @Test
    void deveRetornar404QuandoCodigoExpirouAos601Segundos() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        relogio.avancar(Duration.ofSeconds(601));

        ResponseEntity<Map> r = chamar(HttpMethod.GET, BASE + "/autorizacoes/" + user, tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Código não encontrado");
    }

    @Test
    void deveManterCodigoValidoAos599Segundos() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        relogio.avancar(Duration.ofSeconds(599));

        assertThat(chamar(HttpMethod.GET, BASE + "/autorizacoes/" + user, tokenA, null).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void deveRetornar404QuandoCodigoJaFoiDecidido() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        aprovar(tokenA, user);

        ResponseEntity<Map> r = chamar(HttpMethod.GET, BASE + "/autorizacoes/" + user, tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Código não encontrado");
    }

    // ---------- 401 sem autenticação ----------

    @Test
    void deveRetornar401SemTokenNasRotasAutenticadas() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();

        assertThat(chamar(HttpMethod.GET, BASE + "/autorizacoes/" + user, null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/negar", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.GET, BASE + "/agentes", null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(chamar(HttpMethod.DELETE, BASE + "/agentes/" + UUID.randomUUID(), null, null).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void semTokenNaoDeveAlterarOEstadoDoCodigo() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();

        chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", null, null);

        assertThat(chamar(HttpMethod.GET, BASE + "/autorizacoes/" + user, tokenA, null).getBody())
                .containsEntry("status", "PENDENTE");
    }

    // ---------- aprovar / negar ----------

    @Test
    void deveAprovarComDoisZeroQuatroEVincularOCodigoAoUsuario() {
        Map<?, ?> c = pedirCodigo("x").getBody();

        assertThat(chamar(HttpMethod.POST, BASE + "/autorizacoes/" + c.get("userCode") + "/aprovar", tokenA, null).getStatusCode())
                .isEqualTo(NO_CONTENT);

        String statusEUsuario = jdbc.queryForObject(
                "select status || ':' || usuario_id from autorizacao_dispositivo where user_code_hash = ?",
                String.class, com.controlerotina.auth.service.CodigoDispositivo.hashUserCode(c.get("userCode").toString()));
        assertThat(statusEUsuario).startsWith("APROVADO:");
    }

    @Test
    void deveNegarENaoPermitirSessaoComOCodigoNegado() {
        Map<?, ?> c = pedirCodigo("x").getBody();

        assertThat(chamar(HttpMethod.POST, BASE + "/autorizacoes/" + c.get("userCode") + "/negar", tokenA, null).getStatusCode())
                .isEqualTo(NO_CONTENT);

        ResponseEntity<Map> t = trocar(c.get("deviceCode").toString());
        assertThat(t.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(t.getBody().get("title")).isEqualTo("Autorização negada");
        assertThat(t.getHeaders().get(HttpHeaders.SET_COOKIE)).isNullOrEmpty();
    }

    @Test
    void deveRetornar409CodigoJaDecididoAoNegarCodigoJaAprovadoEManterAprovado() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        aprovar(tokenA, c.get("userCode").toString());

        ResponseEntity<Map> r = chamar(HttpMethod.POST, BASE + "/autorizacoes/" + c.get("userCode") + "/negar", tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody().get("title")).isEqualTo("Código já decidido");
        relogio.avancar(Duration.ofSeconds(6));
        assertThat(trocar(c.get("deviceCode").toString()).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void deveRetornar409AoAprovarDuasVezes() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        aprovar(tokenA, user);

        ResponseEntity<Map> r = chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", tokenB, null);

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody().get("title")).isEqualTo("Código já decidido");
    }

    @Test
    void deveRetornar404AoAprovarOuNegarCodigoExpirado() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        relogio.avancar(Duration.ofSeconds(601));

        ResponseEntity<Map> aprovar = chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", tokenA, null);
        ResponseEntity<Map> negar = chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/negar", tokenA, null);

        assertThat(aprovar.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(aprovar.getBody().get("title")).isEqualTo("Código não encontrado");
        assertThat(negar.getStatusCode()).isEqualTo(NOT_FOUND);
    }

    @Test
    void deveRetornar404AoAprovarCodigoInexistente() {
        ResponseEntity<Map> r = chamar(HttpMethod.POST, BASE + "/autorizacoes/ZZZZ-ZZZZ/aprovar", tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Código não encontrado");
    }

    @Test
    void aprovacaoConcorrenteDeDoisUsuariosDeveDarUm204EUm409() throws Exception {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> a = () -> {
                largada.await();
                return chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", tokenA, null).getStatusCode().value();
            };
            Callable<Integer> b = () -> {
                largada.await();
                return chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", tokenB, null).getStatusCode().value();
            };
            Future<Integer> fa = pool.submit(a);
            Future<Integer> fb = pool.submit(b);
            largada.countDown();

            assertThat(List.of(fa.get(), fb.get())).containsExactlyInAnyOrder(204, 409);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void codigoAprovadoPorUsuarioAGeraSessaoDoUsuarioA() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        aprovar(tokenA, c.get("userCode").toString());

        ResponseEntity<Map> t = trocar(c.get("deviceCode").toString());

        String access = t.getBody().get("accessToken").toString();
        assertThat(chamar(HttpMethod.GET, "/me", access, null).getBody()).containsEntry("email", emailA);
    }

    // ---------- token ----------

    @Test
    void deveTrocarCodigoAprovadoPorAccessECookieDeRefresh() {
        Map<?, ?> c = pedirCodigo("Linux, Cursor").getBody();
        aprovar(tokenA, c.get("userCode").toString());

        ResponseEntity<Map> t = trocar(c.get("deviceCode").toString());

        assertThat(t.getStatusCode()).isEqualTo(OK);
        assertThat(t.getBody().get("accessToken").toString()).isNotBlank();
        String cookie = refreshSetCookie(t);
        assertThat(cookie).containsIgnoringCase("HttpOnly").containsIgnoringCase("Path=/auth");
        assertThat(maxAgeSeconds(cookie)).isEqualTo(30 * 24 * 60 * 60);
    }

    @Test
    void deveRetornar202SemSessaoNemCookieEnquantoPendente() {
        Map<?, ?> c = pedirCodigo("x").getBody();

        ResponseEntity<Map> t = trocar(c.get("deviceCode").toString());

        assertThat(t.getStatusCode()).isEqualTo(ACCEPTED);
        assertThat(t.getBody() == null || !t.getBody().containsKey("accessToken")).isTrue();
        assertThat(t.getHeaders().get(HttpHeaders.SET_COOKIE)).isNullOrEmpty();
    }

    @Test
    void deveRetornar409CodigoJaUtilizadoNaEntregaRepetidaSemEmitirNovoToken() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        aprovar(tokenA, c.get("userCode").toString());
        assertThat(trocar(c.get("deviceCode").toString()).getStatusCode()).isEqualTo(OK);
        Integer tokensAntes = contarRefresh();
        relogio.avancar(Duration.ofSeconds(6));

        ResponseEntity<Map> r = trocar(c.get("deviceCode").toString());

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody().get("title")).isEqualTo("Código já utilizado");
        assertThat(r.getHeaders().get(HttpHeaders.SET_COOKIE)).isNullOrEmpty();
        assertThat(contarRefresh()).isEqualTo(tokensAntes);
    }

    @Test
    void deveRetornar410CodigoExpiradoQuandoNaoHouveDecisaoAte601Segundos() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        relogio.avancar(Duration.ofSeconds(601));

        ResponseEntity<Map> r = trocar(c.get("deviceCode").toString());

        assertThat(r.getStatusCode()).isEqualTo(GONE);
        assertThat(r.getBody().get("title")).isEqualTo("Código expirado");
    }

    @Test
    void deveRetornar404ParaDeviceCodeDesconhecido() {
        ResponseEntity<Map> r = trocar("nunca-emitido-" + UUID.randomUUID());

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Código não encontrado");
    }

    @Test
    void deveRejeitarDeviceCodeEmBrancoOuAusenteSemEmitirSessao() {
        assertThat(trocar("").getStatusCode().value()).isIn(400, 404);
        ResponseEntity<Map> semCorpo = restTemplate.exchange(BASE + "/token", HttpMethod.POST,
                new HttpEntity<>(Map.of(), headers(null)), Map.class);
        assertThat(semCorpo.getStatusCode().value()).isIn(400, 404);
    }

    @Test
    void deveRetornar429PollingRapidoENaoAlterarOEstadoDoCodigo() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        assertThat(trocar(c.get("deviceCode").toString()).getStatusCode()).isEqualTo(ACCEPTED);
        relogio.avancar(Duration.ofSeconds(1));

        ResponseEntity<Map> rapido = trocar(c.get("deviceCode").toString());

        assertThat(rapido.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(rapido.getBody().get("title")).isEqualTo("Muitas tentativas");
        assertThat(chamar(HttpMethod.GET, BASE + "/autorizacoes/" + c.get("userCode"), tokenA, null).getBody())
                .containsEntry("status", "PENDENTE");
        aprovar(tokenA, c.get("userCode").toString());
        relogio.avancar(Duration.ofSeconds(5));
        assertThat(trocar(c.get("deviceCode").toString()).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void pollingA5SegundosNaoDeveReceber429() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        for (int i = 0; i < 5; i++) {
            assertThat(trocar(c.get("deviceCode").toString()).getStatusCode()).isEqualTo(ACCEPTED);
            relogio.avancar(Duration.ofSeconds(5));
        }
    }

    // ---------- agentes ----------

    @Test
    void deveListarAgenteAprovadoQueJaRecebeuASessao() {
        conectarAgente(tokenA, "Linux, Cursor");

        List<Map<String, Object>> lista = listarAgentes(tokenA);

        assertThat(lista).hasSize(1);
        assertThat(lista.get(0)).containsEntry("rotulo", "Linux, Cursor").containsKeys("id", "criadoEm", "ultimoUsoEm");
    }

    @Test
    void deveRetornarListaVaziaQuandoUsuarioSoTemSessoesWeb() {
        assertThat(listarAgentes(tokenA)).isEmpty();
    }

    @Test
    void naoDeveListarAgenteDeOutroUsuario() {
        conectarAgente(tokenB, "Do B");

        assertThat(listarAgentes(tokenA)).isEmpty();
        assertThat(listarAgentes(tokenB)).hasSize(1);
    }

    @Test
    void naoDeveListarAgenteAindaNaoEntregue() {
        Map<?, ?> c = pedirCodigo("pendente").getBody();
        aprovar(tokenA, c.get("userCode").toString());

        assertThat(listarAgentes(tokenA)).isEmpty();
    }

    @Test
    void renovacaoDeveAtualizarUltimoUsoEmEManterIdERotulo() {
        String cookie = conectarAgente(tokenA, "Linux, Cursor");
        Map<String, Object> antes = listarAgentes(tokenA).get(0);
        relogio.avancar(Duration.ofMinutes(5));

        assertThat(refreshCom(cookie).getStatusCode()).isEqualTo(OK);

        Map<String, Object> depois = listarAgentes(cadastrarELogarDeNovo(emailA)).get(0);
        assertThat(depois.get("id")).isEqualTo(antes.get("id"));
        assertThat(depois.get("rotulo")).isEqualTo("Linux, Cursor");
        assertThat(Instant.parse(depois.get("ultimoUsoEm").toString()))
                .isEqualTo(AGORA.plus(Duration.ofMinutes(5)));
    }

    @Test
    void renovacaoDeSessaoWebNaoDeveCriarAgenteNaLista() {
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        refreshCom(refreshCookieValue(login));

        assertThat(listarAgentes(tokenA)).isEmpty();
    }

    // ---------- revogação ----------

    @Test
    void deveRevogarAgenteERetornar401NaRenovacaoSeguinte() {
        String cookie = conectarAgente(tokenA, "Linux, Cursor");
        String id = listarAgentes(tokenA).get(0).get("id").toString();

        ResponseEntity<Map> r = chamar(HttpMethod.DELETE, BASE + "/agentes/" + id, tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(listarAgentes(tokenA)).isEmpty();
        assertThat(refreshCom(cookie).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void deveRevogarOAgenteMesmoDepoisDeVariasRotacoes() {
        String cookie = conectarAgente(tokenA, "Linux, Cursor");
        String id = listarAgentes(tokenA).get(0).get("id").toString();
        ResponseEntity<Map> r1 = refreshCom(cookie);
        ResponseEntity<Map> r2 = refreshCom(refreshCookieValue(r1));
        String ultimo = refreshCookieValue(r2);

        assertThat(chamar(HttpMethod.DELETE, BASE + "/agentes/" + id, tokenA, null).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(refreshCom(ultimo).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void deveRetornar404AgenteNaoEncontradoParaAgenteDeOutroUsuarioEManterConectado() {
        conectarAgente(tokenB, "Do B");
        String idDoB = listarAgentes(tokenB).get(0).get("id").toString();

        ResponseEntity<Map> r = chamar(HttpMethod.DELETE, BASE + "/agentes/" + idDoB, tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Agente não encontrado");
        assertThat(listarAgentes(tokenB)).hasSize(1);
    }

    @Test
    void deveRetornar404AoRevogarDuasVezes() {
        conectarAgente(tokenA, "x");
        String id = listarAgentes(tokenA).get(0).get("id").toString();
        chamar(HttpMethod.DELETE, BASE + "/agentes/" + id, tokenA, null);

        ResponseEntity<Map> r = chamar(HttpMethod.DELETE, BASE + "/agentes/" + id, tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Agente não encontrado");
    }

    @Test
    void deveRetornar404ParaAgenteInexistente() {
        ResponseEntity<Map> r = chamar(HttpMethod.DELETE, BASE + "/agentes/" + UUID.randomUUID(), tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Agente não encontrado");
    }

    @Test
    void revogarAgenteNaoDeveDerrubarSessaoWebDoMesmoUsuario() {
        ResponseEntity<Map> web = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        conectarAgente(tokenA, "x");
        String id = listarAgentes(tokenA).get(0).get("id").toString();

        chamar(HttpMethod.DELETE, BASE + "/agentes/" + id, tokenA, null);

        assertThat(refreshCom(refreshCookieValue(web)).getStatusCode()).isEqualTo(OK);
    }

    // ---------- rótulo imprimível ----------

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"a\nb", "a\tb", "a\u202Eb", "a\u200Bb", "a\u2028b", "a\u0000b", "a\uE000b"})
    void deveRetornar400RotuloInvalidoComControleBidiOuInvisivelENaoCriarCodigo(String rotulo) {
        Integer antes = jdbc.queryForObject("select count(*) from autorizacao_dispositivo", Integer.class);

        ResponseEntity<Map> r = pedirCodigo(rotulo);

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody().get("title")).isEqualTo("Rótulo inválido");
        assertThat(jdbc.queryForObject("select count(*) from autorizacao_dispositivo", Integer.class)).isEqualTo(antes);
    }

    @Test
    void deveAceitarRotuloComAcentoEEmoji() {
        assertThat(pedirCodigo("Mac 🍎, Cláudio – Cursor").getStatusCode()).isEqualTo(OK);
    }

    @Test
    void consultaDeveDevolverAHoraDoPedido() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        relogio.avancar(Duration.ofSeconds(30));

        Map<?, ?> corpo = chamar(HttpMethod.GET, BASE + "/autorizacoes/" + user, tokenA, null).getBody();

        assertThat(Instant.parse(corpo.get("criadoEm").toString())).isEqualTo(AGORA);
        assertThat(Instant.parse(corpo.get("expiraEm").toString())).isEqualTo(AGORA.plusSeconds(600));
    }

    // ---------- aprovar idempotente e negar com usuário ----------

    @Test
    void aprovarDuasVezesPeloMesmoUsuarioDeveDar204NasDuasEManterUmaUnicaEntrega() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        String user = c.get("userCode").toString();
        aprovar(tokenA, user);

        assertThat(chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", tokenA, null).getStatusCode())
                .isEqualTo(NO_CONTENT);

        relogio.avancar(Duration.ofSeconds(6));
        assertThat(trocar(c.get("deviceCode").toString()).getStatusCode()).isEqualTo(OK);
        relogio.avancar(Duration.ofSeconds(6));
        assertThat(trocar(c.get("deviceCode").toString()).getStatusCode()).isEqualTo(CONFLICT);
        assertThat(listarAgentes(tokenA)).hasSize(1);
    }

    @Test
    void aprovarDeNovoDepoisDaEntregaPeloMesmoUsuarioDeveDar204() {
        Map<?, ?> c = pedirCodigo("x").getBody();
        aprovar(tokenA, c.get("userCode").toString());
        relogio.avancar(Duration.ofSeconds(6));
        trocar(c.get("deviceCode").toString());

        assertThat(chamar(HttpMethod.POST, BASE + "/autorizacoes/" + c.get("userCode") + "/aprovar", tokenA, null).getStatusCode())
                .isEqualTo(NO_CONTENT);
    }

    @Test
    void aprovarCodigoNegadoNaoDeveDar204NemMudarOEstado() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/negar", tokenA, null);

        ResponseEntity<Map> r = chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody().get("title")).isEqualTo("Código já decidido");
        assertThat(statusDoCodigo(user)).startsWith("NEGADO:");
    }

    @Test
    void aprovarDeNovoDepoisDeExpirarDeveDar404MesmoPeloMesmoUsuario() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();
        aprovar(tokenA, user);
        relogio.avancar(Duration.ofSeconds(601));

        ResponseEntity<Map> r = chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/aprovar", tokenA, null);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody().get("title")).isEqualTo("Código não encontrado");
    }

    @Test
    void negarDeveGravarOUsuarioQueDecidiu() {
        String user = pedirCodigo("x").getBody().get("userCode").toString();

        chamar(HttpMethod.POST, BASE + "/autorizacoes/" + user + "/negar", tokenB, null);

        String esperado = jdbc.queryForObject("select id from usuario where email = ?", String.class, emailB);
        assertThat(statusDoCodigo(user)).isEqualTo("NEGADO:" + esperado);
    }

    private String statusDoCodigo(String userCode) {
        return jdbc.queryForObject("select status || ':' || coalesce(usuario_id::text, '') from autorizacao_dispositivo where user_code_hash = ?",
                String.class, com.controlerotina.auth.service.CodigoDispositivo.hashUserCode(userCode));
    }

    // ---------- escopo do agente (allowlist) ----------

    @Test
    void agenteMcpDeveAcessarTodasAsRotasDaAllowlist() {
        String access = conectarAgenteComAccess(tokenA, "Linux, Cursor")[0];

        for (String rota : List.of("GET /tarefas", "GET /capacidades/resolvida", "GET /planos", "GET /execucoes",
                "GET /historico/dia", "GET /me", "GET /habitos", "GET /habitos/do-dia", "GET /decidir", "GET /projetos",
                "GET /objetivos", "GET /tags")) {
            ResponseEntity<String> r = chamarTexto(rota, access);
            assertThat(r.getStatusCode().value()).as(rota).isNotIn(401, 403);
            assertThat(r.getBody()).as(rota).doesNotContain("Agente sem permissão");
        }
    }

    @Test
    void agenteMcpDeveReceber403ForaDaAllowlistENaoExecutarAOperacao() {
        String user = pedirCodigo("outro").getBody().get("userCode").toString();
        String[] agente = conectarAgenteComAccess(tokenA, "Linux, Cursor");
        String idAgente = listarAgentes(tokenA).get(0).get("id").toString();

        for (String rota : List.of("POST /tarefas/" + UUID.randomUUID() + "/github-issue", "GET /tarefas/" + UUID.randomUUID() + "/github-issue/previa",
                "DELETE /tarefas/" + UUID.randomUUID(), "PUT /me", "DELETE /me", "GET /me/export", "GET /integracoes/github",
                "POST /auth/dispositivo/autorizacoes/" + user + "/aprovar",
                "POST /auth/dispositivo/autorizacoes/" + user + "/negar",
                "GET /auth/dispositivo/agentes", "DELETE /auth/dispositivo/agentes/" + idAgente)) {
            ResponseEntity<Map> r = chamarComoMap(rota, agente[0]);
            assertThat(r.getStatusCode()).as(rota).isEqualTo(FORBIDDEN);
            assertThat(r.getBody().get("title")).as(rota).isEqualTo("Agente sem permissão");
        }

        assertThat(chamar(HttpMethod.GET, "/me", tokenA, null).getStatusCode()).isEqualTo(OK);
        assertThat(statusDoCodigo(user)).startsWith("PENDENTE:");
        assertThat(listarAgentes(tokenA)).hasSize(1);
    }

    @Test
    void agenteMcpNaoDeveExcluirHabitoDecidirNemTag() {
        String access = conectarAgenteComAccess(tokenA, "x")[0];
        String habito = criar("/habitos", Map.of("titulo", "Correr", "diasSemana", List.of("TERCA"), "duracaoMinutos", 30));
        String item = criar("/decidir", Map.of("titulo", "Carro?"));
        String tag = criar("/tags", Map.of("nome", "foco"));

        for (String rota : List.of("DELETE /habitos/" + habito, "DELETE /decidir/" + item, "DELETE /tags/" + tag)) {
            ResponseEntity<Map> r = chamarComoMap(rota, access);
            assertThat(r.getStatusCode()).as(rota).isEqualTo(FORBIDDEN);
            assertThat(r.getBody().get("title")).as(rota).isEqualTo("Agente sem permissão");
        }

        assertThat(chamar(HttpMethod.GET, "/habitos/" + habito, tokenA, null).getStatusCode()).isEqualTo(OK);
        assertThat(chamar(HttpMethod.GET, "/decidir/" + item, tokenA, null).getStatusCode()).isEqualTo(OK);
        assertThat(chamarTexto("GET /tags", tokenA).getBody()).contains(tag);
    }

    @Test
    void agenteMcpDeveLerItensEEvolucaoELancarECorrigirAvanco() {
        String access = conectarAgenteComAccess(tokenA, "x")[0];
        String meta = criar("/objetivos", Map.of("titulo", "Ler", "alvo", Map.of("valor", 12, "unidade", "livros")));
        String lancamentos = "/objetivos/" + meta + "/lancamentos";
        Map<String, Object> novo = Map.of("id", UUID.randomUUID().toString(), "data", "2026-12-21", "valor", 2);

        for (String rota : List.of("GET /objetivos/" + meta + "/itens", "GET /objetivos/" + meta + "/evolucao",
                "GET " + lancamentos)) {
            assertThat(chamarComoMap(rota, access).getStatusCode()).as(rota).isEqualTo(OK);
        }
        assertThat(chamar(HttpMethod.POST, lancamentos, access, novo).getStatusCode()).isEqualTo(CREATED);
        assertThat(chamar(HttpMethod.POST, lancamentos, access, novo).getStatusCode()).isEqualTo(OK);
        assertThat(chamar(HttpMethod.PATCH, lancamentos + "/" + novo.get("id"), access, Map.of("valor", 1))
                .getStatusCode()).isEqualTo(OK);
        assertThat(jdbc.queryForList(
                "SELECT valor FROM objetivo_lancamento WHERE objetivo_id = ?::uuid", Integer.class, meta)).containsExactly(1);
    }

    @Test
    void agenteMcpNaoDeveRemoverLancamentoNemCriarMetasEmLote() {
        String access = conectarAgenteComAccess(tokenA, "x")[0];
        String meta = criar("/objetivos", Map.of("titulo", "Ler", "alvo", Map.of("valor", 12, "unidade", "livros")));
        String lancamento = UUID.randomUUID().toString();
        assertThat(chamar(HttpMethod.POST, "/objetivos/" + meta + "/lancamentos", tokenA,
                Map.of("id", lancamento, "data", "2026-12-21", "valor", 2)).getStatusCode()).isEqualTo(CREATED);

        ResponseEntity<Map> remocao = chamarComoMap("DELETE /objetivos/" + meta + "/lancamentos/" + lancamento, access);
        ResponseEntity<Map> lote = chamar(HttpMethod.POST, "/objetivos/lote", access,
                Map.of("metas", List.of(Map.of("id", UUID.randomUUID().toString(), "titulo", "Em lote"))));

        for (ResponseEntity<Map> r : List.of(remocao, lote)) {
            assertThat(r.getStatusCode()).isEqualTo(FORBIDDEN);
            assertThat(r.getBody().get("title")).isEqualTo("Agente sem permissão");
        }
        assertThat(jdbc.queryForList(
                "SELECT id::text FROM objetivo_lancamento WHERE objetivo_id = ?::uuid", String.class, meta))
                .containsExactly(lancamento);
        assertThat(jdbc.queryForList(
                "SELECT titulo FROM objetivo WHERE usuario_id = (SELECT usuario_id FROM objetivo WHERE id = ?::uuid)",
                String.class, meta)).containsExactly("Ler");
    }

    @Test
    void agenteMcpDeveReceber404EmMetaDeOutroUsuario() {
        String meta = criar("/objetivos", Map.of("titulo", "Da Ana"));
        String access = conectarAgenteComAccess(cadastrarELogar("outra-meta@exemplo.com"), "x")[0];

        for (String rota : List.of("GET /objetivos/" + meta + "/itens", "GET /objetivos/" + meta + "/evolucao",
                "GET /objetivos/" + meta + "/lancamentos")) {
            ResponseEntity<Map> r = chamarComoMap(rota, access);
            assertThat(r.getStatusCode()).as(rota).isEqualTo(NOT_FOUND);
            assertThat(r.getBody().get("title")).as(rota).isEqualTo("Meta não encontrada");
        }
    }

    private String criar(String caminho, Map<String, Object> corpo) {
        ResponseEntity<Map> r = chamar(HttpMethod.POST, caminho, tokenA, corpo);
        assertThat(r.getStatusCode()).as(caminho).isEqualTo(CREATED);
        return r.getBody().get("id").toString();
    }

    @Test
    void tokenWebNaoDeveReceber403DeAgenteEmGithubIssueEPrevia() {
        UUID id = UUID.randomUUID();
        for (String rota : List.of("POST /tarefas/" + id + "/github-issue", "GET /tarefas/" + id + "/github-issue/previa")) {
            ResponseEntity<String> r = chamarTexto(rota, tokenA);
            assertThat(r.getStatusCode().value()).as(rota).isNotEqualTo(403);
            assertThat(r.getBody()).as(rota).doesNotContain("Agente sem permissão");
        }
    }

    @Test
    void agenteMcpDeveSerRestritoTambemDepoisDaRotacaoDoRefresh() {
        String[] agente = conectarAgenteComAccess(tokenA, "Linux, Cursor");

        ResponseEntity<Map> renovado = refreshCom(agente[1]);

        assertThat(renovado.getStatusCode()).isEqualTo(OK);
        String novoAccess = renovado.getBody().get("accessToken").toString();
        assertThat(payload(novoAccess)).contains("\"origem\":\"MCP\"");
        assertThat(chamarComoMap("PUT /me", novoAccess).getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(chamarTexto("GET /tarefas", novoAccess).getStatusCode().value()).isNotIn(401, 403);
    }

    @Test
    void sessaoWebNaoDeveCarregarClaimOrigemEContinuaAcessandoTudo() {
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        String access = login.getBody().get("accessToken").toString();
        ResponseEntity<Map> renovado = refreshCom(refreshCookieValue(login));

        assertThat(payload(access)).doesNotContain("origem");
        assertThat(payload(renovado.getBody().get("accessToken").toString())).doesNotContain("origem");
        assertThat(chamarTexto("GET /auth/dispositivo/agentes", access).getStatusCode()).isEqualTo(OK);
        assertThat(chamarTexto("GET /projetos", access).getStatusCode()).isNotEqualTo(FORBIDDEN);
    }

    @Test
    void agenteMcpPodeRevogarASiMesmoPeloLogoutPublico() {
        String[] agente = conectarAgenteComAccess(tokenA, "x");
        HttpHeaders h = headers(agente[0]);
        h.add(HttpHeaders.COOKIE, "refresh_token=" + agente[1]);

        ResponseEntity<Map> r = restTemplate.exchange("/auth/logout", HttpMethod.POST, new HttpEntity<>(h), Map.class);

        assertThat(r.getStatusCode().value()).isIn(200, 204);
        assertThat(refreshCom(agente[1]).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    // ---------- revogar agente: só o agente, sem corrida ----------

    @Test
    void agenteRevogadoQueTentaRenovarDeveTomar401SemDerrubarSessaoWebNemOutrosAgentes() {
        ResponseEntity<Map> web = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        String cookieRevogado = conectarAgente(tokenA, "Revogado");
        String cookieOutro = conectarAgente(tokenA, "Outro");
        String idRevogado = listarAgentes(tokenA).stream()
                .filter(a -> "Revogado".equals(a.get("rotulo"))).findFirst().orElseThrow().get("id").toString();
        chamar(HttpMethod.DELETE, BASE + "/agentes/" + idRevogado, tokenA, null);

        assertThat(refreshCom(cookieRevogado).getStatusCode()).isEqualTo(UNAUTHORIZED);

        assertThat(refreshCom(refreshCookieValue(web)).getStatusCode()).isEqualTo(OK);
        assertThat(refreshCom(cookieOutro).getStatusCode()).isEqualTo(OK);
        assertThat(listarAgentes(tokenA)).extracting(a -> a.get("rotulo")).containsExactly("Outro");
    }

    @Test
    void reusoDeRefreshDeAgenteJaRotacionadoDeveRevogarSoEsseAgente() {
        ResponseEntity<Map> web = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        String cookieAntigo = conectarAgente(tokenA, "Reusado");
        String cookieOutro = conectarAgente(tokenA, "Outro");
        String cookieNovo = refreshCookieValue(refreshCom(cookieAntigo));
        relogio.avancar(Duration.ofSeconds(11));

        assertThat(refreshCom(cookieAntigo).getStatusCode()).isEqualTo(UNAUTHORIZED);

        assertThat(refreshCom(cookieNovo).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(refreshCom(refreshCookieValue(web)).getStatusCode()).isEqualTo(OK);
        assertThat(refreshCom(cookieOutro).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void reusoDeRefreshWebAindaDeveDerrubarAFamiliaDoUsuario() {
        ResponseEntity<Map> web = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        String antigo = refreshCookieValue(web);
        String novo = refreshCookieValue(refreshCom(antigo));
        relogio.avancar(Duration.ofSeconds(11));

        assertThat(refreshCom(antigo).getStatusCode()).isEqualTo(UNAUTHORIZED);

        assertThat(refreshCom(novo).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void reusoDeRefreshWebDentroDaJanelaDeveDar401SemDerrubarASessaoDaPrimeiraRotacao() {
        ResponseEntity<Map> web = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        String antigo = refreshCookieValue(web);
        String novo = refreshCookieValue(refreshCom(antigo));
        relogio.avancar(Duration.ofSeconds(10));

        assertThat(refreshCom(antigo).getStatusCode()).isEqualTo(UNAUTHORIZED);

        assertThat(refreshCom(novo).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void refreshWebRevogadoPorLogoutNaoGanhaJanelaEDerrubaAFamilia() {
        ResponseEntity<Map> web = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        String revogado = refreshCookieValue(web);
        String outraSessao = refreshCookieValue(restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class));
        relogio.avancar(Duration.ofSeconds(1)); // logout noutro instante que os logins: sem "sucessor" no mesmo instante
        HttpHeaders h = headers(null);
        h.add(HttpHeaders.COOKIE, "refresh_token=" + revogado);
        restTemplate.exchange("/auth/logout", HttpMethod.POST, new HttpEntity<>(h), Map.class);

        assertThat(refreshCom(revogado).getStatusCode()).isEqualTo(UNAUTHORIZED);

        assertThat(refreshCom(outraSessao).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void duasRenovacoesWebConcorrentesComOMesmoRefreshNaoDevemDerrubarASessao() throws Exception {
        ResponseEntity<Map> web = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", emailA, "senha", SENHA), headers(null)), Map.class);
        String cookie = refreshCookieValue(web);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
            List<java.util.concurrent.Future<ResponseEntity<Map>>> futuros = List.of(
                    pool.submit(() -> { largada.await(); return refreshCom(cookie); }),
                    pool.submit(() -> { largada.await(); return refreshCom(cookie); }));
            largada.countDown();
            List<ResponseEntity<Map>> respostas = List.of(futuros.get(0).get(30, TimeUnit.SECONDS), futuros.get(1).get(30, TimeUnit.SECONDS));

            assertThat(respostas).extracting(r -> r.getStatusCode().value()).containsExactlyInAnyOrder(200, 401);
            String vencedor = refreshCookieValue(respostas.stream().filter(r -> r.getStatusCode() == OK).findFirst().orElseThrow());
            assertThat(refreshCom(vencedor).getStatusCode()).isEqualTo(OK);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void revogarEnquantoARotacaoEstaEmAndamentoNaoDeveDeixarTokenAtivoDoAgente() throws Exception {
        String cookie = conectarAgente(tokenA, "Corrida");
        UUID agenteId = UUID.fromString(listarAgentes(tokenA).get(0).get("id").toString());
        UUID usuarioId = jdbc.queryForObject("select usuario_id from refresh_token where agente_id = ? limit 1", UUID.class, agenteId);
        CountDownLatch rotacionou = new CountDownLatch(1);
        CountDownLatch podeCommitar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // T1: rotaciona e segura o commit (linha antiga travada, token novo ainda invisível)
            Future<?> rotacao = pool.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(st -> {
                refreshTokenService.rotacionar(cookie);
                rotacionou.countDown();
                try {
                    podeCommitar.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(rotacionou.await(30, TimeUnit.SECONDS)).isTrue();
            // T2: revoga e fica bloqueado no lock da linha que T1 acabou de gastar
            Future<?> revogacao = pool.submit(() -> dispositivoService.revogarAgente(usuarioId, agenteId));
            aguardarBloqueioNoBanco();

            podeCommitar.countDown();
            rotacao.get(30, TimeUnit.SECONDS);
            revogacao.get(30, TimeUnit.SECONDS);
        } finally {
            podeCommitar.countDown();
            pool.shutdownNow();
        }

        assertThat(jdbc.queryForObject(
                "select count(*) from refresh_token where agente_id = ? and revoked_at is null", Integer.class, agenteId)).isZero();
        assertThat(refreshCom(cookie).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    private void aguardarBloqueioNoBanco() throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            Integer esperando = jdbc.queryForObject(
                    "select count(*) from pg_stat_activity where wait_event_type = 'Lock' and datname = current_database()", Integer.class);
            if (esperando != null && esperando > 0) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("A revogação não ficou bloqueada esperando a rotação");
    }

    // ---------- limpeza ----------

    @Test
    void limpezaDeveRemoverVencidasHaMaisDeUmDiaEEntreguesEManterPendentesENaoVencidasRecentes() {
        jdbc.update("delete from autorizacao_dispositivo");
        inserir("velha", "PENDENTE", AGORA.minus(Duration.ofDays(2)));
        inserir("entregue", "ENTREGUE", AGORA.minus(Duration.ofDays(2)));
        inserir("venceuHa1h", "PENDENTE", AGORA.minus(Duration.ofHours(1)));
        inserir("noPrazo", "PENDENTE", AGORA.plus(Duration.ofMinutes(5)));

        int removidas = dispositivoService.limparAntigos();

        assertThat(removidas).isEqualTo(2);
        List<String> restantes = jdbc.queryForList("select device_code_hash from autorizacao_dispositivo", String.class);
        assertThat(restantes).containsExactlyInAnyOrder("venceuHa1h", "noPrazo");
    }

    @Test
    void limpezaSemNadaParaRemoverDeveRetornarZero() {
        jdbc.update("delete from autorizacao_dispositivo");
        inserir("noPrazo", "PENDENTE", AGORA.plus(Duration.ofMinutes(5)));

        assertThat(dispositivoService.limparAntigos()).isZero();
    }

    // ---------- helpers ----------

    private void inserir(String hash, String status, Instant expiraEm) {
        jdbc.update("""
                insert into autorizacao_dispositivo
                  (id, device_code_hash, user_code_hash, rotulo, status, expires_at, created_at)
                values (?, ?, ?, 'x', ?, ?, ?)
                """, UUID.randomUUID(), hash, "u-" + hash, status,
                Timestamp.from(expiraEm), Timestamp.from(expiraEm.minus(Duration.ofMinutes(10))));
    }

    private Integer contarRefresh() {
        return jdbc.queryForObject("select count(*) from refresh_token", Integer.class);
    }

    private ResponseEntity<Map> pedirCodigo(String rotulo) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("rotulo", rotulo);
        return restTemplate.exchange(BASE + "/codigo", HttpMethod.POST, new HttpEntity<>(corpo, headers(null)), Map.class);
    }

    private ResponseEntity<Map> trocar(String deviceCode) {
        return restTemplate.exchange(BASE + "/token", HttpMethod.POST,
                new HttpEntity<>(Map.of("deviceCode", deviceCode), headers(null)), Map.class);
    }

    private void aprovar(String token, String userCode) {
        assertThat(chamar(HttpMethod.POST, BASE + "/autorizacoes/" + userCode + "/aprovar", token, null).getStatusCode())
                .isEqualTo(NO_CONTENT);
    }

    /** Pede, aprova e troca o código; devolve {accessToken, valor do cookie de refresh} do agente. */
    private String[] conectarAgenteComAccess(String token, String rotulo) {
        Map<?, ?> c = pedirCodigo(rotulo).getBody();
        aprovar(token, c.get("userCode").toString());
        ResponseEntity<Map> t = trocar(c.get("deviceCode").toString());
        assertThat(t.getStatusCode()).isEqualTo(OK);
        return new String[] {t.getBody().get("accessToken").toString(), refreshCookieValue(t)};
    }

    /** "METODO /caminho" -> chamada com o Bearer dado, corpo lido como texto. */
    private ResponseEntity<String> chamarTexto(String rota, String access) {
        String[] p = rota.split(" ", 2);
        return restTemplate.exchange(p[1], HttpMethod.valueOf(p[0]), new HttpEntity<>(headers(access)), String.class);
    }

    private ResponseEntity<Map> chamarComoMap(String rota, String access) {
        String[] p = rota.split(" ", 2);
        return restTemplate.exchange(p[1], HttpMethod.valueOf(p[0]), new HttpEntity<>(headers(access)), Map.class);
    }

    private static String payload(String jwt) {
        return new String(java.util.Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Pede, aprova e troca o código; devolve o valor do cookie de refresh do agente. */
    private String conectarAgente(String token, String rotulo) {
        Map<?, ?> c = pedirCodigo(rotulo).getBody();
        aprovar(token, c.get("userCode").toString());
        ResponseEntity<Map> t = trocar(c.get("deviceCode").toString());
        assertThat(t.getStatusCode()).isEqualTo(OK);
        return refreshCookieValue(t);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listarAgentes(String token) {
        ResponseEntity<List> r = restTemplate.exchange(BASE + "/agentes", HttpMethod.GET,
                new HttpEntity<>(headers(token)), List.class);
        assertThat(r.getStatusCode()).isEqualTo(OK);
        return new ArrayList<>((List<Map<String, Object>>) r.getBody());
    }

    private ResponseEntity<Map> refreshCom(String cookie) {
        HttpHeaders h = headers(null);
        h.add(HttpHeaders.COOKIE, "refresh_token=" + cookie);
        return restTemplate.exchange("/auth/refresh", HttpMethod.POST, new HttpEntity<>(h), Map.class);
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        return cadastrarELogarDeNovo(email);
    }

    private String cadastrarELogarDeNovo(String email) {
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class);
        return login.getBody().get("accessToken").toString();
    }

    private ResponseEntity<Map> chamar(HttpMethod method, String path, String token, Object corpo) {
        return restTemplate.exchange(path, method, new HttpEntity<>(corpo, headers(token)), Map.class);
    }

    private static HttpHeaders headers(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            h.setBearerAuth(token);
        }
        return h;
    }

    private static String refreshSetCookie(ResponseEntity<?> response) {
        List<String> cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertThat(cookies).isNotNull().isNotEmpty();
        return cookies.stream().filter(c -> c.startsWith("refresh_token=")).findFirst()
                .orElseThrow(() -> new AssertionError("Cookie refresh_token ausente: " + cookies));
    }

    private static String refreshCookieValue(ResponseEntity<?> response) {
        String valor = refreshSetCookie(response).substring("refresh_token=".length());
        int fim = valor.indexOf(';');
        return fim >= 0 ? valor.substring(0, fim) : valor;
    }

    private static Integer maxAgeSeconds(String setCookie) {
        for (String parte : setCookie.split(";")) {
            String p = parte.trim();
            if (p.regionMatches(true, 0, "Max-Age=", 0, 8)) {
                return Integer.parseInt(p.substring(8));
            }
        }
        return null;
    }
}
