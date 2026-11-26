package com.controlerotina.integracao.github.client;

import java.security.interfaces.RSAPrivateKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.controlerotina.integracao.github.GithubAppProperties;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * Único ponto de chamada à API do GitHub, autenticado como o App (JWT RS256). Rede, timeout, 5xx,
 * 401/403 e resposta malformada viram {@link GithubIndisponivelException} (502). Timeouts vêm de
 * {@code spring.http.clients.*}.
 */
@Component
public class GithubAppClient {

    private static final Logger log = LoggerFactory.getLogger(GithubAppClient.class);
    static final Duration FOLGA_RELOGIO = Duration.ofSeconds(60);
    static final Duration VALIDADE_JWT = Duration.ofMinutes(9);

    private final GithubAppProperties properties;
    private final Clock clock;
    private final @Nullable RSAPrivateKey chave;
    private final RestClient rest;

    public GithubAppClient(GithubAppProperties properties, Clock clock, RestClient.Builder builder) {
        this.properties = properties;
        this.clock = clock;
        this.chave = properties.disponivel() ? ChavePrivadaGithub.ler(properties.privateKey()) : null;
        String slug = properties.slug();
        this.rest = builder
                .baseUrl(properties.apiUrlOuPadrao())
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.USER_AGENT, slug == null || slug.isBlank() ? "controle-rotina" : slug)
                .build();
    }

    public boolean disponivel() {
        return chave != null;
    }

    /** {@code GET /app/installations/{id}}; 404 vira vazio. */
    public Optional<InstalacaoGithub> buscarInstalacao(long installationId) {
        String jwt = jwtDoApp();
        return chamar(() -> rest.get()
                .uri("/app/installations/{id}", installationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status == 404) {
                        return Optional.<InstalacaoGithub>empty();
                    }
                    exigirSucesso(status);
                    RespostaInstalacao corpo = response.bodyTo(RespostaInstalacao.class);
                    if (corpo == null || corpo.id() == null || corpo.account() == null
                            || corpo.account().login() == null || corpo.account().login().isBlank()) {
                        log.warn("GitHub devolveu instalação sem id ou account.login");
                        throw new GithubIndisponivelException();
                    }
                    return Optional.of(new InstalacaoGithub(corpo.id(), corpo.account().login()));
                }));
    }

    /** {@code DELETE /app/installations/{id}}; devolve {@code false} se o GitHub já não conhece a instalação. */
    public boolean desinstalar(long installationId) {
        String jwt = jwtDoApp();
        return chamar(() -> rest.delete()
                .uri("/app/installations/{id}", installationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status == 404) {
                        return false;
                    }
                    exigirSucesso(status);
                    return true;
                }));
    }

    String jwtDoApp() {
        if (chave == null) {
            throw new IntegracaoGithubIndisponivelException();
        }
        Instant agora = clock.instant();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.appId())
                .issueTime(Date.from(agora.minus(FOLGA_RELOGIO)))
                .expirationTime(Date.from(agora.plus(VALIDADE_JWT)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        try {
            jwt.sign(new RSASSASigner(chave));
        } catch (JOSEException e) {
            throw new IllegalStateException("Falha ao assinar o JWT do GitHub App", e);
        }
        return jwt.serialize();
    }

    private static void exigirSucesso(int status) {
        if (status >= 200 && status < 300) {
            return;
        }
        if (status == 401 || status == 403) {
            log.warn("GitHub recusou o JWT do App (status {}): confira APP_GITHUB_APP_ID e a chave privada", status);
        } else {
            log.warn("GitHub respondeu status {}", status);
        }
        throw new GithubIndisponivelException();
    }

    private static <T> T chamar(java.util.function.Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (GithubIndisponivelException e) {
            throw e;
        } catch (RestClientException e) {
            log.warn("Falha ao chamar o GitHub: {}", e.getClass().getSimpleName());
            throw new GithubIndisponivelException();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaInstalacao(@Nullable Long id, @Nullable Conta account) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Conta(@Nullable String login) {
    }
}
