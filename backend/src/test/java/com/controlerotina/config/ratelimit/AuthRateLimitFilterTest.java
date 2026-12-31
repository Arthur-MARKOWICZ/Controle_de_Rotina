package com.controlerotina.config.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.FilterChain;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AuthRateLimitFilterTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-29T12:00:00Z"), ZoneOffset.UTC);

    private AuthRateLimitFilter filter;
    private AtomicInteger chainCalls;
    private FilterChain countingChain;

    @BeforeEach
    void setUp() {
        filter = new AuthRateLimitFilter(new RateLimitProperties(true, 5, null), CLOCK);
        chainCalls = new AtomicInteger();
        countingChain = (request, response) -> chainCalls.incrementAndGet();
    }

    @Test
    void deveRetornar429QuandoLoginExcedeLimite() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletResponse ok = new MockHttpServletResponse();
            filter.doFilter(loginRequest("10.0.0.1"), ok, countingChain);
            assertThat(ok.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        assertThat(chainCalls.get()).isEqualTo(5);

        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(loginRequest("10.0.0.1"), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        JsonNode body = JSON.readTree(blocked.getContentAsByteArray());
        assertThat(body.get("status").asInt()).isEqualTo(429);
        assertThat(body.get("title").asString()).containsIgnoringCase("muitas");
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveRetornar429QuandoCadastroExcedeLimite() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(cadastroRequest("10.0.0.1"), new MockHttpServletResponse(), countingChain);
        }

        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(cadastroRequest("10.0.0.1"), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveAceitar20EBloquearA21aConfirmacaoDeEmail() throws Exception {
        AuthRateLimitFilter prod = new AuthRateLimitFilter(new RateLimitProperties(true, 20, null), CLOCK);
        for (int i = 0; i < 20; i++) {
            MockHttpServletResponse ok = new MockHttpServletResponse();
            prod.doFilter(post("/auth/email/confirmar", "10.0.0.1"), ok, countingChain);
            assertThat(ok.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        MockHttpServletResponse bloqueada = new MockHttpServletResponse();

        prod.doFilter(post("/auth/email/confirmar", "10.0.0.1"), bloqueada, countingChain);

        assertThat(bloqueada.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(JSON.readTree(bloqueada.getContentAsByteArray()).get("title").asString())
                .isEqualTo("Muitas tentativas");
        assertThat(chainCalls.get()).isEqualTo(20);
    }

    @Test
    void naoDeveLimitarRefresh() throws Exception {
        for (int i = 0; i < 6; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(post("/auth/refresh", "10.0.0.1"), response, countingChain);
            assertThat(response.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        assertThat(chainCalls.get()).isEqualTo(6);
    }

    @Test
    void naoDeveLimitarOutrosPaths() throws Exception {
        for (int i = 0; i < 6; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(post("/tarefas", "10.0.0.1"), response, countingChain);
            assertThat(response.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        assertThat(chainCalls.get()).isEqualTo(6);
    }

    @Test
    void deveSeguirChainQuandoAbaixoDoLimite() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(loginRequest("10.0.0.1"), response, countingChain);

        assertThat(chainCalls.get()).isEqualTo(1);
        assertThat(response.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void naoDeveBloquearQuandoDesabilitado() throws Exception {
        AuthRateLimitFilter disabled = new AuthRateLimitFilter(new RateLimitProperties(false, 5, null), CLOCK);

        for (int i = 0; i < 6; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            disabled.doFilter(loginRequest("10.0.0.1"), response, countingChain);
            assertThat(response.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        assertThat(chainCalls.get()).isEqualTo(6);
    }

    @Test
    void deveIsolarLimitePorIp() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(loginRequest("10.0.0.1"), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(loginRequest("10.0.0.1"), blocked, countingChain);
        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());

        MockHttpServletResponse other = new MockHttpServletResponse();
        filter.doFilter(loginRequest("10.0.0.2"), other, countingChain);
        assertThat(other.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(6);
    }

    @Test
    void deveAceitar20EBloquearA21ComLimiteDeProducao() throws Exception {
        AuthRateLimitFilter prod = new AuthRateLimitFilter(new RateLimitProperties(true, 20, null), CLOCK);
        for (int i = 0; i < 20; i++) {
            MockHttpServletResponse ok = new MockHttpServletResponse();
            prod.doFilter(loginRequest("10.0.0.1"), ok, countingChain);
            assertThat(ok.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }

        MockHttpServletResponse blocked = new MockHttpServletResponse();
        prod.doFilter(loginRequest("10.0.0.1"), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        JsonNode body = JSON.readTree(blocked.getContentAsByteArray());
        assertThat(body.get("status").asInt()).isEqualTo(429);
        assertThat(body.get("title").asString()).isEqualTo("Muitas tentativas");
        assertThat(chainCalls.get()).isEqualTo(20);
    }

    @Test
    void deveIgnorarXForwardedForForjadoEBloquearMesmoClienteComValoresDiferentes() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest r = loginRequest("203.0.113.9");
            r.addHeader("X-Forwarded-For", "198.51.100." + i);
            filter.doFilter(r, new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletRequest forjada = loginRequest("203.0.113.9");
        forjada.addHeader("X-Forwarded-For", "198.51.100.200");
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(forjada, blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(JSON.readTree(blocked.getContentAsByteArray()).get("title").asString())
                .isEqualTo("Muitas tentativas");
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveIgnorarXForwardedForMesmoDeProxyLocal() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest r = loginRequest("172.18.0.1");
            r.addHeader("X-Forwarded-For", "203.0.113." + i);
            filter.doFilter(r, new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletRequest r = loginRequest("172.18.0.1");
        r.addHeader("X-Forwarded-For", "203.0.113.99");
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(r, blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void deveSepararClientesPorXRealIpQuandoConexaoVemDeProxyLocal() throws Exception {
        for (String proxy : new String[] {"127.0.0.1", "172.18.0.1", "172.16.0.1", "172.31.255.254", "::1"}) {
            AuthRateLimitFilter f = new AuthRateLimitFilter(new RateLimitProperties(true, 5, null), CLOCK);
            for (int i = 0; i < 5; i++) {
                f.doFilter(comRealIp(proxy, "198.51.100.5"), new MockHttpServletResponse(), countingChain);
            }
            MockHttpServletResponse blockedA = new MockHttpServletResponse();
            f.doFilter(comRealIp(proxy, "198.51.100.5"), blockedA, countingChain);
            MockHttpServletResponse okB = new MockHttpServletResponse();
            f.doFilter(comRealIp(proxy, "198.51.100.6"), okB, countingChain);

            assertThat(blockedA.getStatus()).as(proxy).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
            assertThat(okB.getStatus()).as(proxy).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
    }

    @Test
    void deveIgnorarXRealIpQuandoConexaoVemDeEnderecoPublico() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(comRealIp("203.0.113.9", "198.51.100." + i), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(comRealIp("203.0.113.9", "198.51.100.77"), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveUsarEnderecoDaConexaoQuandoXRealIpEmBranco() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(comRealIp("172.18.0.1", "  "), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(comRealIp("172.18.0.1", " "), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveUsarRemoteAddrBrutoSemExcecaoQuandoRemoteAddrNaoELiteral() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(comRealIp("nao-e-ip", "198.51.100." + i), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(comRealIp("nao-e-ip", "198.51.100.99"), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveIgnorarXRealIpQueNaoEIpLiteralEUsarEnderecoDaConexao() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(comRealIp("172.18.0.1", "lixo-" + i), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(comRealIp("172.18.0.1", "outro-lixo"), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveReconhecerProxyConfiguradoIpv6EIpv4ESepararClientesPorXRealIp() throws Exception {
        for (String proxy : new String[] {"fd00::1", "fdff::1", "100.64.0.1", "100.127.255.254"}) {
            AuthRateLimitFilter f = comProxies("fd00::/8", "100.64.0.0/10");
            for (int i = 0; i < 5; i++) {
                f.doFilter(comRealIp(proxy, "198.51.100.5"), new MockHttpServletResponse(), countingChain);
            }
            MockHttpServletResponse blockedA = new MockHttpServletResponse();
            f.doFilter(comRealIp(proxy, "198.51.100.5"), blockedA, countingChain);
            MockHttpServletResponse okB = new MockHttpServletResponse();
            f.doFilter(comRealIp(proxy, "198.51.100.6"), okB, countingChain);

            assertThat(blockedA.getStatus()).as(proxy).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
            assertThat(okB.getStatus()).as(proxy).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
    }

    @Test
    void naoDeveConfiarEmPeerForaDosCidrsConfiguradosNemDoLoopback() throws Exception {
        // fora de fd00::/8 e de 100.64.0.0/10 (bordas incluidas) e privados que nao foram configurados
        for (String peer : new String[] {"100.63.255.255", "100.128.0.1", "fc00::1", "fe00::1", "192.168.1.2", "172.18.0.1", "2001:db8::1"}) {
            AuthRateLimitFilter f = comProxies("fd00::/8", "100.64.0.0/10");
            for (int i = 0; i < 5; i++) {
                f.doFilter(comRealIp(peer, "198.51.100." + i), new MockHttpServletResponse(), countingChain);
            }
            MockHttpServletResponse blocked = new MockHttpServletResponse();
            f.doFilter(comRealIp(peer, "198.51.100.200"), blocked, countingChain);

            assertThat(blocked.getStatus()).as(peer).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
    }

    @Test
    void deveIgnorarXRealIpDePeerPrivadoForaDoPadraoDeTrustedProxies() throws Exception {
        for (String peer : new String[] {"192.168.1.2", "fd00::1", "172.15.255.255", "172.32.0.0"}) {
            AuthRateLimitFilter f = new AuthRateLimitFilter(new RateLimitProperties(true, 5, null), CLOCK);
            for (int i = 0; i < 5; i++) {
                f.doFilter(comRealIp(peer, "198.51.100." + i), new MockHttpServletResponse(), countingChain);
            }
            MockHttpServletResponse blocked = new MockHttpServletResponse();
            f.doFilter(comRealIp(peer, "198.51.100.200"), blocked, countingChain);

            assertThat(blocked.getStatus()).as(peer).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
    }

    @Test
    void deveUsarPadraoEConfiarEmDockerELoopbackQuandoTrustedProxiesVazio() throws Exception {
        assertThat(new RateLimitProperties(true, 5, List.of()).trustedProxies()).containsExactly("172.16.0.0/12");
        AuthRateLimitFilter f = comProxies();
        for (int i = 0; i < 5; i++) {
            f.doFilter(comRealIp("172.18.0.5", "198.51.100.5"), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse bloqueadoA = new MockHttpServletResponse();
        f.doFilter(comRealIp("172.18.0.5", "198.51.100.5"), bloqueadoA, countingChain);
        MockHttpServletResponse okB = new MockHttpServletResponse();
        f.doFilter(comRealIp("172.18.0.5", "198.51.100.6"), okB, countingChain);

        assertThat(bloqueadoA.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(okB.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void deveFalharNaInicializacaoQuandoTrustedProxiesTemCidrInvalido() {
        for (String invalido : new String[] {"lixo", "10.0.0.0", "10.0.0.0/33", "::/129", "10.0.0.0/-1", "10.0.0.0/x", "/8", "",
                "172.16/12", "172.16.0/12", "0.0.0.0/0", "::/0", "10.0.0.0/+12", "10.0.0.0/\u0661\u0662", "10.0.0.0/1000", "10.0.0.0/8/8"}) {
            assertThatThrownBy(() -> comProxies(invalido))
                    .as(invalido)
                    .isExactlyInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("trusted-proxies");
        }
    }

    @Test
    void deveUsarRedeDockerComoPadraoQuandoTrustedProxiesAusente() {
        assertThat(new RateLimitProperties(true, 5, null).trustedProxies()).containsExactly("172.16.0.0/12");
    }

    @Test
    void naoDeveValidarTrustedProxiesQuandoLimiteDesabilitado() {
        assertThatCode(() -> new AuthRateLimitFilter(new RateLimitProperties(false, 5, List.of("lixo")), CLOCK))
                .doesNotThrowAnyException();
    }

    @Test
    void deveLogarWarnLimitadoSemVazarValorDoCabecalhoQuandoXRealIpValidoVemDePeerNaoConfiavel() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(AuthRateLimitFilter.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        try {
            AtomicLong agora = new AtomicLong(CLOCK.millis());
            Clock mutavel = new Clock() {
                @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
                @Override public Clock withZone(java.time.ZoneId z) { return this; }
                @Override public Instant instant() { return Instant.ofEpochMilli(agora.get()); }
            };
            AuthRateLimitFilter f = new AuthRateLimitFilter(new RateLimitProperties(true, 50, null), mutavel);
            for (int i = 0; i < 5; i++) {
                f.doFilter(comRealIp("192.168.1.2", "198.51.100." + i), new MockHttpServletResponse(), countingChain);
            }
            f.doFilter(comRealIp("192.168.1.2", "texto-arbitrario"), new MockHttpServletResponse(), countingChain);
            f.doFilter(comRealIp("172.18.0.1", "198.51.100.9"), new MockHttpServletResponse(), countingChain);
            assertThat(logs.list).hasSize(1);
            assertThat(logs.list.get(0).getLevel()).isEqualTo(Level.WARN);
            assertThat(logs.list.get(0).getFormattedMessage()).contains("192.168.1.2").doesNotContain("198.51.100");

            agora.addAndGet(60_000);
            f.doFilter(comRealIp("192.168.1.2", "198.51.100.77"), new MockHttpServletResponse(), countingChain);

            assertThat(logs.list).hasSize(2);
        } finally {
            logger.detachAppender(logs);
        }
    }

    @Test
    void naoDeveFalharNemLogarQuandoRemoteAddrNulo() throws Exception {
        MockHttpServletRequest r = post("/auth/login", "10.0.0.1");
        r.setRemoteAddr(null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(r, response, countingChain);

        assertThat(response.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    private AuthRateLimitFilter comProxies(String... cidrs) {
        return new AuthRateLimitFilter(new RateLimitProperties(true, 5, List.of(cidrs)), CLOCK);
    }

    @Test
    void deveNormalizarZonaIpv6DoXRealIp() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(comRealIp("127.0.0.1", "2001:db8:1:2::5%1"), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(comRealIp("127.0.0.1", "2001:db8:1:2::5"), blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveCompartilharLimiteEntreEnderecosIpv6DoMesmoSlash64() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(loginRequest("2001:db8:1:2::" + (i + 1)), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(loginRequest("2001:db8:1:2:ffff::9"), blocked, countingChain);
        MockHttpServletResponse outroPrefixo = new MockHttpServletResponse();
        filter.doFilter(loginRequest("2001:db8:1:3::1"), outroPrefixo, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(outroPrefixo.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void naoDeveAvancarContadorEmRequisicaoBloqueada() throws Exception {
        for (int i = 0; i < 5; i++) {
            filter.doFilter(loginRequest("10.0.0.1"), new MockHttpServletResponse(), countingChain);
        }
        for (int i = 0; i < 3; i++) {
            MockHttpServletResponse blocked = new MockHttpServletResponse();
            filter.doFilter(loginRequest("10.0.0.1"), blocked, countingChain);
            assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        assertThat(chainCalls.get()).isEqualTo(5);
    }

    @Test
    void deveRetornar429NaRequisicaoDoLimiteEmEsqueciSenhaERedefinir() throws Exception {
        for (String path : new String[] {"/auth/senha/esqueci", "/auth/senha/redefinir"}) {
            AuthRateLimitFilter prod = new AuthRateLimitFilter(new RateLimitProperties(true, 20, null), CLOCK);
            for (int i = 0; i < 20; i++) {
                MockHttpServletResponse ok = new MockHttpServletResponse();
                prod.doFilter(post(path, "10.0.0.9"), ok, countingChain);
                assertThat(ok.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
            }
            MockHttpServletResponse blocked = new MockHttpServletResponse();
            prod.doFilter(post(path, "10.0.0.9"), blocked, countingChain);

            assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
            assertThat(JSON.readTree(blocked.getContentAsByteArray()).get("title").asString())
                    .isEqualTo("Muitas tentativas");
        }
    }

    @Test
    void naoDeveAfetarOutroIpEmEsqueciSenha() throws Exception {
        for (int i = 0; i < 6; i++) {
            filter.doFilter(post("/auth/senha/esqueci", "10.0.0.1"), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse other = new MockHttpServletResponse();
        filter.doFilter(post("/auth/senha/esqueci", "10.0.0.2"), other, countingChain);

        assertThat(other.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(6);
    }

    @Test
    void naoDeveLimitarRefreshAposEsgotarEsqueciSenha() throws Exception {
        for (int i = 0; i < 6; i++) {
            filter.doFilter(post("/auth/senha/esqueci", "10.0.0.1"), new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletResponse refresh = new MockHttpServletResponse();
        filter.doFilter(post("/auth/refresh", "10.0.0.1"), refresh, countingChain);

        assertThat(refresh.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(6);
    }

    @Test
    void naoDeveLimitarGetEmEsqueciSenha() throws Exception {
        for (int i = 0; i < 8; i++) {
            MockHttpServletRequest get = new MockHttpServletRequest("GET", "/auth/senha/esqueci");
            get.setServletPath("/auth/senha/esqueci");
            get.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(get, response, countingChain);
            assertThat(response.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        assertThat(chainCalls.get()).isEqualTo(8);
    }

    private static MockHttpServletRequest comRealIp(String remoteAddr, String realIp) {
        MockHttpServletRequest request = post("/auth/login", remoteAddr);
        request.addHeader("X-Real-IP", realIp);
        return request;
    }

    private static MockHttpServletRequest loginRequest(String ip) {
        return post("/auth/login", ip);
    }

    private static MockHttpServletRequest cadastroRequest(String ip) {
        return post("/usuarios", ip);
    }

    private static MockHttpServletRequest post(String path, String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.setRemoteAddr(ip);
        return request;
    }
}
