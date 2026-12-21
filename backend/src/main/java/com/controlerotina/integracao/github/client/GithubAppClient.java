package com.controlerotina.integracao.github.client;

import java.security.interfaces.RSAPrivateKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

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
import com.controlerotina.shared.exception.PermissaoGithubAusenteException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * Único ponto de chamada à API do GitHub, autenticado como o App (JWT RS256) ou como a instalação
 * (installation token, guardado em memória até perto de expirar). Rede, timeout, 5xx,
 * 401/403 e resposta malformada viram {@link GithubIndisponivelException} (502). Timeouts vêm de
 * {@code spring.http.clients.*}.
 */
@Component
public class GithubAppClient {

    private static final Logger log = LoggerFactory.getLogger(GithubAppClient.class);
    static final Duration FOLGA_RELOGIO = Duration.ofSeconds(60);
    static final Duration VALIDADE_JWT = Duration.ofMinutes(9);
    static final Duration MARGEM_RENOVACAO_TOKEN = Duration.ofMinutes(5);
    static final int POR_PAGINA = 100;
    static final int MAX_PAGINAS = 30;

    private final GithubAppProperties properties;
    private final Clock clock;
    private final @Nullable RSAPrivateKey chave;
    private final RestClient rest;
    private final ConcurrentHashMap<Long, TokenInstalacao> tokens = new ConcurrentHashMap<>();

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
                    return Optional.of(new InstalacaoGithub(
                            corpo.id(), corpo.account().login(), escritaEmIssues(corpo.permissions()),
                            corpo.htmlUrl(), corpo.account().type()));
                }));
    }

    /** {@code permissions} ausente ou fora do formato conta como sem permissão (nunca como erro). */
    private static boolean escritaEmIssues(@Nullable Object permissions) {
        return permissions instanceof Map<?, ?> mapa && "write".equals(mapa.get("issues"));
    }

    /** {@code DELETE /app/installations/{id}}; devolve {@code false} se o GitHub já não conhece a instalação. */
    public boolean desinstalar(long installationId) {
        tokens.remove(installationId);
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

    /**
     * Todos os repositórios que a instalação acessa ({@code GET /installation/repositories}), percorrendo
     * as páginas até {@code total_count} ou até {@link #MAX_PAGINAS}. Nome em minúsculas.
     */
    public List<RepoGithub> listarRepositorios(long installationId) {
        String token = tokenDaInstalacao(installationId);
        List<RepoGithub> repos = new ArrayList<>();
        for (int pagina = 1; pagina <= MAX_PAGINAS; pagina++) {
            int numero = pagina;
            PaginaRepositorios corpo = chamar(() -> rest.get()
                    .uri("/installation/repositories?per_page={porPagina}&page={pagina}", POR_PAGINA, numero)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 401) {
                            tokens.remove(installationId);
                        }
                        exigirSucesso(status);
                        return response.bodyTo(PaginaRepositorios.class);
                    }));
            if (corpo == null || corpo.totalCount() == null || corpo.repositories() == null) {
                log.warn("GitHub devolveu página de repositórios sem total_count ou repositories");
                throw new GithubIndisponivelException();
            }
            for (RespostaRepositorio item : corpo.repositories()) {
                if (item == null || item.id() == null || item.fullName() == null || item.fullName().isBlank()) {
                    log.warn("GitHub devolveu repositório sem id ou full_name");
                    throw new GithubIndisponivelException();
                }
                repos.add(new RepoGithub(item.id(), item.fullName().toLowerCase(Locale.ROOT),
                        Boolean.TRUE.equals(item.privado())));
            }
            if (corpo.repositories().isEmpty() || repos.size() >= corpo.totalCount()) {
                return repos;
            }
        }
        log.warn("Instalação com mais de {} páginas de repositórios; lista truncada", MAX_PAGINAS);
        return repos;
    }

    /**
     * {@code GET /repos/{owner}/{repo}} com o token da instalação. O GitHub redireciona um repo renomeado;
     * o nome devolvido é o {@code full_name} atual, em minúsculas.
     */
    public RepoGithub buscarRepositorio(long installationId, String nome) {
        String[] partes = partesDoNome(nome);
        String token = tokenDaInstalacao(installationId);
        RespostaRepositorio corpo = chamar(() -> rest.get()
                .uri("/repos/{owner}/{repo}", partes[0], partes[1])
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange((request, response) -> {
                    exigirSucessoComToken(response.getStatusCode().value(), installationId);
                    return response.bodyTo(RespostaRepositorio.class);
                }));
        if (corpo == null || corpo.id() == null || corpo.fullName() == null || corpo.fullName().isBlank()) {
            log.warn("GitHub devolveu repositório sem id ou full_name");
            throw new GithubIndisponivelException();
        }
        return new RepoGithub(corpo.id(), corpo.fullName().toLowerCase(Locale.ROOT), Boolean.TRUE.equals(corpo.privado()));
    }

    /** {@code POST /repos/{owner}/{repo}/issues}; o {@code body} vai omitido quando vazio. */
    public IssueCriada criarIssue(long installationId, String nome, String titulo, String corpo) {
        String[] partes = partesDoNome(nome);
        String token = tokenDaInstalacao(installationId);
        Map<String, String> pedido = new LinkedHashMap<>();
        pedido.put("title", titulo);
        if (corpo != null && !corpo.isEmpty()) {
            pedido.put("body", corpo);
        }
        RespostaIssue resposta = chamar(() -> rest.post()
                .uri("/repos/{owner}/{repo}/issues", partes[0], partes[1])
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(pedido)
                .exchange((request, response) -> {
                    exigirSucessoComToken(response.getStatusCode().value(), installationId);
                    return response.bodyTo(RespostaIssue.class);
                }));
        if (resposta == null || resposta.id() == null || resposta.id() < 1
                || resposta.number() == null || resposta.number() < 1
                || resposta.htmlUrl() == null || resposta.htmlUrl().isBlank()) {
            log.warn("GitHub devolveu issue sem id, number ou html_url");
            throw new GithubIndisponivelException();
        }
        return new IssueCriada(resposta.id(), resposta.number(), resposta.htmlUrl());
    }

    /** Fecha a issue como "não planejada" ({@code PATCH .../issues/{n}}). Usado para compensar issue órfã. */
    public void fecharIssue(long installationId, String nome, int numero) {
        String[] partes = partesDoNome(nome);
        String token = tokenDaInstalacao(installationId);
        chamar(() -> rest.patch()
                .uri("/repos/{owner}/{repo}/issues/{numero}", partes[0], partes[1], numero)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .body(Map.of("state", "closed", "state_reason", "not_planned"))
                .exchange((request, response) -> {
                    exigirSucessoComToken(response.getStatusCode().value(), installationId);
                    return null;
                }));
    }

    /**
     * Token da instalação ({@code POST /app/installations/{id}/access_tokens}), reaproveitado até
     * {@link #MARGEM_RENOVACAO_TOKEN} antes de expirar. O token nunca vai para o log.
     */
    String tokenDaInstalacao(long installationId) {
        TokenInstalacao atual = tokens.get(installationId);
        if (atual != null && clock.instant().isBefore(atual.expiraEm().minus(MARGEM_RENOVACAO_TOKEN))) {
            return atual.token();
        }
        String jwt = jwtDoApp();
        TokenInstalacao novo = chamar(() -> rest.post()
                .uri("/app/installations/{id}/access_tokens", installationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status == 404) {
                        log.warn("GitHub não conhece a instalação ao emitir o token (removida no GitHub?)");
                        throw new GithubIndisponivelException();
                    }
                    exigirSucesso(status);
                    RespostaToken corpo = response.bodyTo(RespostaToken.class);
                    if (corpo == null || corpo.token() == null || corpo.token().isBlank() || corpo.expiresAt() == null) {
                        log.warn("GitHub devolveu token de instalação sem token ou expires_at");
                        throw new GithubIndisponivelException();
                    }
                    try {
                        return new TokenInstalacao(corpo.token(), Instant.parse(corpo.expiresAt()));
                    } catch (DateTimeParseException e) {
                        log.warn("GitHub devolveu expires_at inválido no token de instalação");
                        throw new GithubIndisponivelException();
                    }
                }));
        tokens.put(installationId, novo);
        return novo.token();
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

    /**
     * Status de uma chamada feita com o token da instalação: 401 tira o token do cache, 403 é permissão
     * ausente; o resto segue {@link #exigirSucesso}.
     */
    private void exigirSucessoComToken(int status, long installationId) {
        if (status == 401) {
            tokens.remove(installationId);
        }
        if (status == 403) {
            log.warn("GitHub recusou o token da instalação (403): App sem a permissão necessária?");
            throw new PermissaoGithubAusenteException();
        }
        exigirSucesso(status);
    }

    private static String[] partesDoNome(String nome) {
        String[] partes = nome == null ? new String[0] : nome.split("/", -1);
        if (partes.length != 2 || partes[0].isBlank() || partes[1].isBlank()) {
            throw new IllegalArgumentException("Repositório GitHub inválido: " + nome);
        }
        return partes;
    }

    private static <T> T chamar(java.util.function.Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (GithubIndisponivelException | PermissaoGithubAusenteException e) {
            throw e;
        } catch (RestClientException e) {
            log.warn("Falha ao chamar o GitHub: {}", e.getClass().getSimpleName());
            throw new GithubIndisponivelException();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaInstalacao(
            @Nullable Long id,
            @Nullable Conta account,
            @Nullable Object permissions,
            @JsonProperty("html_url") @Nullable String htmlUrl
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Conta(@Nullable String login, @Nullable String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaToken(@Nullable String token, @JsonProperty("expires_at") @Nullable String expiresAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PaginaRepositorios(
            @JsonProperty("total_count") @Nullable Integer totalCount,
            @Nullable List<RespostaRepositorio> repositories
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaRepositorio(
            @Nullable Long id,
            @JsonProperty("full_name") @Nullable String fullName,
            @JsonProperty("private") @Nullable Boolean privado
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaIssue(
            @Nullable Long id,
            @Nullable Integer number,
            @JsonProperty("html_url") @Nullable String htmlUrl
    ) {
    }

    private record TokenInstalacao(String token, Instant expiraEm) {
    }
}
