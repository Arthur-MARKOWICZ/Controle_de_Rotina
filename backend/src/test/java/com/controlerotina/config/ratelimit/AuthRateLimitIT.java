package com.controlerotina.config.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.rate-limit.enabled=true",
                "app.rate-limit.requests-per-minute=5"
        }
)
@AutoConfigureTestRestTemplate
@Testcontainers
class AuthRateLimitIT {

    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Test
    void devePermitirUsoNormalEBloquearRajadaDeLogin() {
        String ip = "203.0.113.10";
        String email = "rate-" + UUID.randomUUID() + "@email.com";

        assertThat(restTemplate.postForEntity(
                "/usuarios",
                json(Map.of("nome", "Usuario Rate", "email", email, "senha", SENHA), ip),
                Map.class
        ).getStatusCode()).isEqualTo(CREATED);

        for (int i = 0; i < 4; i++) {
            ResponseEntity<Map> login = restTemplate.postForEntity(
                    "/auth/login",
                    json(Map.of("email", email, "senha", SENHA), ip),
                    Map.class
            );
            assertThat(login.getStatusCode()).isEqualTo(OK);
        }

        ResponseEntity<Map> bloqueado = restTemplate.postForEntity(
                "/auth/login",
                json(Map.of("email", email, "senha", "SenhaErrada@1"), ip),
                Map.class
        );
        assertThat(bloqueado.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(bloqueado.getBody()).isNotNull();
        assertThat(bloqueado.getBody().get("status")).isEqualTo(429);
        assertThat(bloqueado.getBody().get("title").toString()).containsIgnoringCase("muitas");
    }

    @Test
    void deveBloquearRajadaDeCadastro() {
        String ip = "203.0.113.20";

        for (int i = 0; i < 5; i++) {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    "/usuarios",
                    json(Map.of(
                            "nome", "Usuario " + i,
                            "email", "cad-" + i + "-" + UUID.randomUUID() + "@email.com",
                            "senha", SENHA
                    ), ip),
                    Map.class
            );
            assertThat(response.getStatusCode()).isEqualTo(CREATED);
        }

        ResponseEntity<Map> bloqueado = restTemplate.postForEntity(
                "/usuarios",
                json(Map.of(
                        "nome", "Usuario Extra",
                        "email", "cad-extra-" + UUID.randomUUID() + "@email.com",
                        "senha", SENHA
                ), ip),
                Map.class
        );
        assertThat(bloqueado.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(bloqueado.getBody()).isNotNull();
        assertThat(bloqueado.getBody().get("status")).isEqualTo(429);
        assertThat(bloqueado.getBody().get("title")).isEqualTo("Muitas tentativas");
    }

    @Test
    void naoDeveLimitarRefreshNemLoginDeOutroIp() {
        String ipA = "203.0.113.30";
        String ipB = "203.0.113.31";
        String email = "rate-iso-" + UUID.randomUUID() + "@email.com";

        assertThat(restTemplate.postForEntity(
                "/usuarios",
                json(Map.of("nome", "Usuario Rate Iso", "email", email, "senha", SENHA), ipA),
                Map.class
        ).getStatusCode()).isEqualTo(CREATED);

        for (int i = 0; i < 5; i++) {
            restTemplate.postForEntity(
                    "/auth/login",
                    json(Map.of("email", email, "senha", SENHA), ipA),
                    Map.class
            );
        }
        ResponseEntity<Map> bloqueadoA = restTemplate.postForEntity(
                "/auth/login",
                json(Map.of("email", email, "senha", SENHA), ipA),
                Map.class
        );
        assertThat(bloqueadoA.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(bloqueadoA.getBody()).isNotNull();
        assertThat(bloqueadoA.getBody().get("title").toString()).containsIgnoringCase("muitas");

        ResponseEntity<Map> loginB = restTemplate.postForEntity(
                "/auth/login",
                json(Map.of("email", email, "senha", SENHA), ipB),
                Map.class
        );
        assertThat(loginB.getStatusCode()).isEqualTo(OK);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Real-IP", ipA);
        for (int i = 0; i < 6; i++) {
            ResponseEntity<Map> refresh = restTemplate.postForEntity(
                    "/auth/refresh",
                    new HttpEntity<>(Map.of(), headers),
                    Map.class
            );
            assertThat(refresh.getStatusCode().value()).isNotEqualTo(429);
        }
    }

    @Test
    void deveBloquearLoginQuandoXForwardedForMudaACadaRequisicao() {
        String email = "rate-xff-" + UUID.randomUUID() + "@email.com";
        HttpHeaders base = new HttpHeaders();
        base.setContentType(MediaType.APPLICATION_JSON);
        base.set("X-Real-IP", "203.0.113.50");
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Usuario Xff", "email", email, "senha", SENHA), base),
                Map.class).getStatusCode()).isEqualTo(CREATED);

        // remoteAddr do TestRestTemplate e loopback: X-Real-IP identifica o cliente, XFF e ignorado
        ResponseEntity<Map> ultimo = null;
        for (int i = 0; i < 5; i++) {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Real-IP", "203.0.113.50");
            headers.set("X-Forwarded-For", "198.51.100." + i);
            ultimo = restTemplate.postForEntity("/auth/login",
                    new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers), Map.class);
        }
        assertThat(ultimo.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(ultimo.getBody().get("title")).isEqualTo("Muitas tentativas");
    }

    @Test
    void getNaoDeveContarParaOLimiteDeLogin() {
        String ip = "203.0.113.40";
        for (int i = 0; i < 6; i++) {
            restTemplate.getForEntity("/me", Map.class);
        }
        String email = "rate-get-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity(
                "/usuarios",
                json(Map.of("nome", "Usuario Get", "email", email, "senha", SENHA), ip),
                Map.class
        ).getStatusCode()).isEqualTo(CREATED);
    }

    @Autowired
    RateLimitProperties properties;

    @Test
    void deveSepararClientesPorXRealIpQuandoPeerEhLoopbackEBindingTrazPadraoDoYaml() {
        // binding real do application.yml: app.rate-limit.trusted-proxies
        assertThat(properties.trustedProxies()).containsExactly("172.16.0.0/12");

        String esgotado = "203.0.113.60";
        String outro = "203.0.113.61";
        for (int i = 0; i < 5; i++) {
            assertThat(cadastrar(esgotado).getStatusCode()).isEqualTo(CREATED);
        }
        ResponseEntity<Map> bloqueado = cadastrar(esgotado);
        assertThat(bloqueado.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(bloqueado.getBody()).isNotNull();
        assertThat(bloqueado.getBody().get("title")).isEqualTo("Muitas tentativas");

        assertThat(cadastrar(outro).getStatusCode()).isEqualTo(CREATED);
    }

    // peer nao confiavel nao e simulavel via TestRestTemplate (remoteAddr e sempre loopback, confiavel por codigo);
    // a exclusao de peer fora da lista fica coberta em AuthRateLimitFilterTest.
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(FiltroConfig.class);

    // sem @Configuration: classe aninhada anotada substituiria a deteccao do @SpringBootApplication
    @EnableConfigurationProperties(RateLimitProperties.class)
    static class FiltroConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        AuthRateLimitFilter filtro(RateLimitProperties p, Clock clock) {
            return new AuthRateLimitFilter(p, clock);
        }
    }

    @Test
    void deveBindarListaConfiguradaDeTrustedProxies() {
        runner.withPropertyValues("app.rate-limit.enabled=true", "app.rate-limit.requests-per-minute=5",
                        "app.rate-limit.trusted-proxies[0]=10.0.0.0/8", "app.rate-limit.trusted-proxies[1]=fd00::/8")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(RateLimitProperties.class).trustedProxies())
                            .containsExactly("10.0.0.0/8", "fd00::/8");
                });
    }

    @Test
    void deveUsarPadraoQuandoTrustedProxiesVazio() {
        runner.withPropertyValues("app.rate-limit.enabled=true", "app.rate-limit.trusted-proxies=")
                .run(ctx -> assertThat(ctx.getBean(RateLimitProperties.class).trustedProxies())
                        .containsExactly("172.16.0.0/12"));
    }

    @Test
    void deveDerrubarContextoQuandoTrustedProxiesTemCidrInvalido() {
        runner.withPropertyValues("app.rate-limit.enabled=true", "app.rate-limit.trusted-proxies[0]=10.0.0.0/99")
                .run(ctx -> assertThat(ctx).hasFailed().getFailure()
                        .hasRootCauseInstanceOf(IllegalArgumentException.class)
                        .rootCause().hasMessageContaining("app.rate-limit.trusted-proxies"));
    }

    @Test
    void naoDeveValidarTrustedProxiesQuandoLimiteDesabilitado() {
        runner.withPropertyValues("app.rate-limit.enabled=false", "app.rate-limit.trusted-proxies[0]=lixo")
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }

    private ResponseEntity<Map> cadastrar(String realIp) {
        return restTemplate.postForEntity("/usuarios", json(Map.of(
                "nome", "Usuario Sep", "email", "sep-" + UUID.randomUUID() + "@email.com", "senha", SENHA), realIp),
                Map.class);
    }

    private static HttpEntity<Map<String, String>> json(Map<String, String> body, String realIp) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Real-IP", realIp);
        return new HttpEntity<>(body, headers);
    }
}
