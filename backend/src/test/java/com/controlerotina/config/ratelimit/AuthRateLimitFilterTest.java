package com.controlerotina.config.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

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
        filter = new AuthRateLimitFilter(new RateLimitProperties(true, 5), CLOCK);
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
        AuthRateLimitFilter disabled = new AuthRateLimitFilter(new RateLimitProperties(false, 5), CLOCK);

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
        AuthRateLimitFilter prod = new AuthRateLimitFilter(new RateLimitProperties(true, 20), CLOCK);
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
    void deveUsarPrimeiroIpDoXffIgnorandoGatewayAoFinal() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest r = loginRequest("172.18.0.1");
            r.addHeader("X-Forwarded-For", "203.0.113.7, 172.18.0.1");
            filter.doFilter(r, new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletRequest sameClient = loginRequest("172.18.0.1");
        sameClient.addHeader("X-Forwarded-For", "203.0.113.7, 172.18.0.1");
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(sameClient, blocked, countingChain);
        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());

        MockHttpServletRequest otherClient = loginRequest("172.18.0.1");
        otherClient.addHeader("X-Forwarded-For", "203.0.113.8, 172.18.0.1");
        MockHttpServletResponse other = new MockHttpServletResponse();
        filter.doFilter(otherClient, other, countingChain);
        assertThat(other.getStatus()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(6);
    }

    @Test
    void deveUsarXRealIpQuandoXffAusenteOuEmBranco() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest r = loginRequest("172.18.0.1");
            r.addHeader("X-Forwarded-For", "  ");
            r.addHeader("X-Real-IP", "198.51.100.5");
            filter.doFilter(r, new MockHttpServletResponse(), countingChain);
        }
        MockHttpServletRequest r = loginRequest("172.18.0.1");
        r.addHeader("X-Real-IP", "198.51.100.5");
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(r, blocked, countingChain);

        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chainCalls.get()).isEqualTo(5);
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
            AuthRateLimitFilter prod = new AuthRateLimitFilter(new RateLimitProperties(true, 20), CLOCK);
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
