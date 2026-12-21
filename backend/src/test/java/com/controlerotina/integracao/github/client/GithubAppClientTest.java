package com.controlerotina.integracao.github.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.controlerotina.integracao.github.ChavesGithubTeste;
import com.controlerotina.integracao.github.GithubAppProperties;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

class GithubAppClientTest {

    private static final Instant AGORA = Instant.parse("2026-11-26T03:00:00Z");
    private static final String API = "https://api.github.test";

    private MockRestServiceServer servidor;
    private GithubAppClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        GithubAppProperties props = new GithubAppProperties(
                "4242", "controle-rotina", ChavesGithubTeste.pemPkcs8(), null, API);
        client = new GithubAppClient(props, Clock.fixed(AGORA, ZoneOffset.UTC), builder);
    }

    @Test
    void deveBuscarInstalacaoComJwtDoAppAssinado() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        servidor.expect(requestTo(API + "/app/installations/123"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-GitHub-Api-Version", "2022-11-28"))
                .andExpect(header("Accept", "application/vnd.github+json"))
                .andExpect(request -> authorization.set(request.getHeaders().getFirst("Authorization")))
                .andRespond(withSuccess(
                        "{\"id\":123,\"account\":{\"login\":\"fulano\",\"type\":\"User\"},\"app_id\":4242}",
                        MediaType.APPLICATION_JSON));

        assertThat(client.buscarInstalacao(123)).contains(new InstalacaoGithub(123, "fulano", false, null, "User"));

        SignedJWT jwt = SignedJWT.parse(authorization.get().substring("Bearer ".length()));
        assertThat(jwt.verify(new RSASSAVerifier(ChavesGithubTeste.publica()))).isTrue();
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo("4242");
        assertThat(claims.getIssueTime().toInstant()).isEqualTo(AGORA.minusSeconds(60));
        assertThat(claims.getExpirationTime().toInstant()).isEqualTo(AGORA.plusSeconds(9 * 60));
        servidor.verify();
    }

    @Test
    void deveLerHtmlUrlETipoDaConta() {
        servidor.expect(requestTo(API + "/app/installations/123")).andRespond(withSuccess(
                "{\"id\":123,\"html_url\":\"https://github.com/organizations/acme/settings/installations/123\","
                        + "\"account\":{\"login\":\"acme\",\"type\":\"Organization\"}}",
                MediaType.APPLICATION_JSON));

        assertThat(client.buscarInstalacao(123)).contains(new InstalacaoGithub(
                123, "acme", false, "https://github.com/organizations/acme/settings/installations/123", "Organization"));
    }

    @Test
    void instalacaoDesconhecidaDeveVirarVazio() {
        servidor.expect(requestTo(API + "/app/installations/999")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.buscarInstalacao(999)).isEmpty();
    }

    @Test
    void desinstalarInstalacaoJaRemovidaDeveDevolverFalse() {
        servidor.expect(requestTo(API + "/app/installations/123"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.desinstalar(123)).isFalse();
    }

    @Test
    void desinstalarComSucessoDeveDevolverTrue() {
        servidor.expect(requestTo(API + "/app/installations/123"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThat(client.desinstalar(123)).isTrue();
        servidor.verify();
    }

    @Test
    void respostaSemLoginDeveSerTratadaComoMalformada() {
        servidor.expect(requestTo(API + "/app/installations/123"))
                .andRespond(withSuccess("{\"id\":123,\"account\":{}}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.buscarInstalacao(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void erro500DoGithubDeveVirarGithubIndisponivel() {
        servidor.expect(requestTo(API + "/app/installations/123")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.buscarInstalacao(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void jwtRecusadoDeveVirarGithubIndisponivel() {
        servidor.expect(requestTo(API + "/app/installations/123")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.desinstalar(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void timeoutDeveVirarGithubIndisponivel() {
        servidor.expect(requestTo(API + "/app/installations/123")).andRespond(withException(new SocketTimeoutException()));

        assertThatThrownBy(() -> client.buscarInstalacao(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void semConfiguracaoNaoDeveChamarOGithub() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer semChamadas = MockRestServiceServer.bindTo(builder).build();
        GithubAppClient semApp = new GithubAppClient(
                new GithubAppProperties("", "", "", null, null), Clock.systemUTC(), builder);

        assertThat(semApp.disponivel()).isFalse();
        assertThatThrownBy(() -> semApp.buscarInstalacao(1)).isInstanceOf(IntegracaoGithubIndisponivelException.class);
        semChamadas.verify();
    }

    @Test
    void chavePreenchidaEInvalidaDeveDerrubarAPartida() {
        GithubAppProperties quebrada = new GithubAppProperties("1", "app", "não-é-pem", null, API);

        assertThatThrownBy(() -> new GithubAppClient(quebrada, Clock.systemUTC(), RestClient.builder()))
                .isInstanceOf(IllegalStateException.class);
    }

    // ---------- permissions.issues na instalação ----------

    private boolean issuesEscritaPara(String corpo) {
        servidor.expect(requestTo(API + "/app/installations/123"))
                .andRespond(withSuccess(corpo, MediaType.APPLICATION_JSON));
        return client.buscarInstalacao(123).orElseThrow().issuesEscrita();
    }

    @Test
    void permissaoIssuesWriteDeveContarComoEscrita() {
        assertThat(issuesEscritaPara(
                "{\"id\":123,\"account\":{\"login\":\"fulano\"},\"permissions\":{\"issues\":\"write\",\"metadata\":\"read\"}}"))
                .isTrue();
    }

    @Test
    void permissaoIssuesReadNaoDeveContarComoEscrita() {
        assertThat(issuesEscritaPara(
                "{\"id\":123,\"account\":{\"login\":\"fulano\"},\"permissions\":{\"issues\":\"read\"}}"))
                .isFalse();
    }

    @Test
    void permissionsAusenteOuSemIssuesNaoDeveContarComoEscrita() {
        assertThat(issuesEscritaPara("{\"id\":123,\"account\":{\"login\":\"fulano\"}}")).isFalse();
        servidor.reset();
        assertThat(issuesEscritaPara(
                "{\"id\":123,\"account\":{\"login\":\"fulano\"},\"permissions\":{\"metadata\":\"read\"}}"))
                .isFalse();
    }

    @Test
    void permissionsMalformadoNaoDeveDerrubarABuscaNemContarComoEscrita() {
        assertThat(issuesEscritaPara("{\"id\":123,\"account\":{\"login\":\"fulano\"},\"permissions\":\"write\"}"))
                .isFalse();
        servidor.reset();
        assertThat(issuesEscritaPara("{\"id\":123,\"account\":{\"login\":\"fulano\"},\"permissions\":null}"))
                .isFalse();
    }
}
