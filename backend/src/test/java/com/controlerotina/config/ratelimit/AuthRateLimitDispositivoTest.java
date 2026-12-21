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
import tools.jackson.databind.json.JsonMapper;

/** Limites por IP do fluxo de dispositivo: /codigo no balde do login (20/min), /token (30/min) e consulta/aprovar/negar (30/min). */
class AuthRateLimitDispositivoTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private AuthRateLimitFilter filter;
    private AtomicInteger chain;
    private FilterChain contador;

    @BeforeEach
    void setUp() {
        filter = new AuthRateLimitFilter(new RateLimitProperties(true, 20, null), CLOCK);
        chain = new AtomicInteger();
        contador = (req, res) -> chain.incrementAndGet();
    }

    private static MockHttpServletRequest post(String path, String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.setRemoteAddr(ip);
        return request;
    }

    private MockHttpServletResponse chamar(String path, String ip) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(post(path, ip), response, contador);
        return response;
    }

    private MockHttpServletResponse chamarGet(String path, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, contador);
        return response;
    }

    @Test
    void devePermitirAs20PrimeirasRequisicoesDeCodigo() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(chamar("/auth/dispositivo/codigo", "10.0.0.1").getStatus())
                    .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
        assertThat(chain.get()).isEqualTo(20);
    }

    @Test
    void deveRetornar429ComTituloMuitasTentativasNa21aRequisicaoDeCodigo() throws Exception {
        for (int i = 0; i < 20; i++) {
            chamar("/auth/dispositivo/codigo", "10.0.0.1");
        }

        MockHttpServletResponse bloqueada = chamar("/auth/dispositivo/codigo", "10.0.0.1");

        assertThat(bloqueada.getStatus()).isEqualTo(429);
        assertThat(JSON.readTree(bloqueada.getContentAsByteArray()).get("title").asString()).isEqualTo("Muitas tentativas");
        assertThat(chain.get()).isEqualTo(20);
    }

    @Test
    void pollingNormalDeTokenNaoDeveReceber429() throws Exception {
        for (int i = 0; i < 12; i++) {
            assertThat(chamar("/auth/dispositivo/token", "10.0.0.1").getStatus())
                    .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
    }

    @Test
    void tokenDeveComportarDoisAgentesNoMesmoIpEBloquearA31a() throws Exception {
        for (int i = 0; i < 30; i++) {
            assertThat(chamar("/auth/dispositivo/token", "10.0.0.1").getStatus()).isNotEqualTo(429);
        }

        MockHttpServletResponse bloqueada = chamar("/auth/dispositivo/token", "10.0.0.1");

        assertThat(bloqueada.getStatus()).isEqualTo(429);
        assertThat(JSON.readTree(bloqueada.getContentAsByteArray()).get("title").asString()).isEqualTo("Muitas tentativas");
        assertThat(chain.get()).isEqualTo(30);
    }

    @Test
    void tokenNaoDeveDividirBaldeComLoginNemComCodigo() throws Exception {
        for (int i = 0; i < 21; i++) {
            chamar("/auth/login", "10.0.0.1");
        }
        assertThat(chamar("/auth/dispositivo/codigo", "10.0.0.1").getStatus()).isEqualTo(429);

        assertThat(chamar("/auth/dispositivo/token", "10.0.0.1").getStatus()).isNotEqualTo(429);
    }

    @Test
    void esgotarTokenNaoDeveBloquearLogin() throws Exception {
        for (int i = 0; i < 31; i++) {
            chamar("/auth/dispositivo/token", "10.0.0.1");
        }

        assertThat(chamar("/auth/login", "10.0.0.1").getStatus()).isNotEqualTo(429);
    }

    @Test
    void consultaAprovarENegarDevemSomarNoMesmoBaldeEBloquearA31a() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(chamarGet("/auth/dispositivo/autorizacoes/AAAA-BBB" + i, "10.0.0.1").getStatus()).isNotEqualTo(429);
            assertThat(chamar("/auth/dispositivo/autorizacoes/AAAA-BBB" + i + "/aprovar", "10.0.0.1").getStatus()).isNotEqualTo(429);
            assertThat(chamar("/auth/dispositivo/autorizacoes/AAAA-BBB" + i + "/negar", "10.0.0.1").getStatus()).isNotEqualTo(429);
        }

        MockHttpServletResponse bloqueada = chamarGet("/auth/dispositivo/autorizacoes/WDJB-MJHT", "10.0.0.1");

        assertThat(bloqueada.getStatus()).isEqualTo(429);
        assertThat(JSON.readTree(bloqueada.getContentAsByteArray()).get("title").asString()).isEqualTo("Muitas tentativas");
        assertThat(chain.get()).isEqualTo(30);
    }

    @Test
    void esgotarConsultaEDecisaoNaoDeveBloquearLoginDoMesmoIp() throws Exception {
        for (int i = 0; i < 31; i++) {
            chamarGet("/auth/dispositivo/autorizacoes/WDJB-MJHT", "10.0.0.1");
        }

        assertThat(chamar("/auth/login", "10.0.0.1").getStatus()).isNotEqualTo(429);
    }

    @Test
    void usoHumanoNormalDeConsultaEAprovacaoNaoDeveReceber429() throws Exception {
        for (String codigo : new String[] {"AAAA-BBBB", "CCCC-DDDD"}) {
            assertThat(chamarGet("/auth/dispositivo/autorizacoes/" + codigo, "10.0.0.1").getStatus()).isNotEqualTo(429);
            assertThat(chamar("/auth/dispositivo/autorizacoes/" + codigo + "/aprovar", "10.0.0.1").getStatus()).isNotEqualTo(429);
        }
    }

    @Test
    void decisaoDeveIsolarOLimitePorIp() throws Exception {
        for (int i = 0; i < 31; i++) {
            chamarGet("/auth/dispositivo/autorizacoes/WDJB-MJHT", "10.0.0.1");
        }

        assertThat(chamarGet("/auth/dispositivo/autorizacoes/WDJB-MJHT", "10.0.0.2").getStatus()).isNotEqualTo(429);
    }

    @Test
    void deveIsolarOLimiteDeCodigoPorIp() throws Exception {
        for (int i = 0; i < 21; i++) {
            chamar("/auth/dispositivo/codigo", "10.0.0.1");
        }

        assertThat(chamar("/auth/dispositivo/codigo", "10.0.0.2").getStatus())
                .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void getDeAgentesNaoDeveContarParaOLimite() throws Exception {
        for (int i = 0; i < 30; i++) {
            MockHttpServletRequest get = new MockHttpServletRequest("GET", "/auth/dispositivo/agentes");
            get.setServletPath("/auth/dispositivo/agentes");
            get.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(get, response, contador);
            assertThat(response.getStatus()).isNotEqualTo(429);
        }
    }

    @Test
    void limiteDesligadoNaoDeveBloquearTokenNemDecisao() throws Exception {
        AuthRateLimitFilter desligado = new AuthRateLimitFilter(new RateLimitProperties(false, 20, null), CLOCK);
        for (int i = 0; i < 40; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            desligado.doFilter(post("/auth/dispositivo/token", "10.0.0.1"), response, contador);
            assertThat(response.getStatus()).isNotEqualTo(429);
        }
    }

    @Test
    void limiteDesligadoNaoDeveBloquearCodigo() throws Exception {
        AuthRateLimitFilter desligado = new AuthRateLimitFilter(new RateLimitProperties(false, 20, null), CLOCK);
        for (int i = 0; i < 30; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            desligado.doFilter(post("/auth/dispositivo/codigo", "10.0.0.1"), response, contador);
            assertThat(response.getStatus()).isNotEqualTo(429);
        }
    }
}
