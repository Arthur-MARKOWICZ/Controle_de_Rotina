package com.controlerotina.integracao.github.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.controlerotina.integracao.github.ChavesGithubTeste;
import com.controlerotina.integracao.github.GithubAppProperties;
import com.controlerotina.shared.exception.GithubIndisponivelException;

/** Installation token (cache, renovação, invalidação) e listagem paginada de repositórios. */
@ExtendWith(OutputCaptureExtension.class)
class GithubAppClientInstalacaoTest {

    private static final Instant AGORA = Instant.parse("2026-11-26T03:00:00Z");
    private static final String API = "https://api.github.test";
    private static final String EXPIRA = "2026-11-26T04:00:00Z";

    private RelogioMutavel relogio;
    private MockRestServiceServer servidor;
    private GithubAppClient client;

    @BeforeEach
    void setUp() {
        relogio = new RelogioMutavel(AGORA);
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(false).build();
        GithubAppProperties props = new GithubAppProperties(
                "4242", "controle-rotina", ChavesGithubTeste.pemPkcs8(), null, API);
        client = new GithubAppClient(props, relogio, builder);
    }

    // ---- token da instalação ----

    @Test
    void deveReaproveitarTokenEnquantoNaoEstiverPertoDeExpirar() {
        esperarToken(123, "ghs_um", EXPIRA);

        assertThat(client.tokenDaInstalacao(123)).isEqualTo("ghs_um");
        relogio.avancar(Duration.ofMinutes(54));
        assertThat(client.tokenDaInstalacao(123)).isEqualTo("ghs_um");

        servidor.verify();
    }

    @Test
    void deveRenovarQuandoFaltamMenosDeCincoMinutos() {
        esperarToken(123, "ghs_um", EXPIRA);
        esperarToken(123, "ghs_dois", "2026-11-26T05:00:00Z");

        client.tokenDaInstalacao(123);
        relogio.avancar(Duration.ofMinutes(56));

        assertThat(client.tokenDaInstalacao(123)).isEqualTo("ghs_dois");
        servidor.verify();
    }

    @Test
    void devePedirTokenNovoDepoisDeDesinstalar() {
        esperarToken(123, "ghs_um", EXPIRA);
        servidor.expect(requestTo(API + "/app/installations/123"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        esperarToken(123, "ghs_dois", EXPIRA);

        client.tokenDaInstalacao(123);
        client.desinstalar(123);

        assertThat(client.tokenDaInstalacao(123)).isEqualTo("ghs_dois");
        servidor.verify();
    }

    @Test
    void instalacoesDiferentesDevemTerTokensDiferentes() {
        esperarToken(1, "ghs_a", EXPIRA);
        esperarToken(2, "ghs_b", EXPIRA);

        assertThat(client.tokenDaInstalacao(1)).isEqualTo("ghs_a");
        assertThat(client.tokenDaInstalacao(2)).isEqualTo("ghs_b");
    }

    @Test
    void instalacaoDesconhecidaAoPedirTokenDeveVirarGithubIndisponivel() {
        servidor.expect(requestTo(API + "/app/installations/123/access_tokens"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.tokenDaInstalacao(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void erro500AoPedirTokenDeveVirarGithubIndisponivel() {
        servidor.expect(requestTo(API + "/app/installations/123/access_tokens"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.tokenDaInstalacao(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void respostaDeTokenSemTokenOuComDataInvalidaDeveVirarGithubIndisponivel() {
        servidor.expect(requestTo(API + "/app/installations/123/access_tokens"))
                .andRespond(withSuccess("{\"expires_at\":\"" + EXPIRA + "\"}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo(API + "/app/installations/123/access_tokens"))
                .andRespond(withSuccess("{\"token\":\"ghs_x\",\"expires_at\":\"amanhã\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.tokenDaInstalacao(123)).isInstanceOf(GithubIndisponivelException.class);
        assertThatThrownBy(() -> client.tokenDaInstalacao(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void tokenNaoDeveAparecerNoLog(CapturedOutput saida) {
        esperarToken(123, "ghs_segredo", EXPIRA);
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.listarRepositorios(123)).isInstanceOf(GithubIndisponivelException.class);

        assertThat(saida.getAll()).doesNotContain("ghs_segredo");
    }

    // ---- listagem de repositórios ----

    @Test
    void deveListarRepositoriosComNomeEmMinusculasEPrivado() {
        esperarToken(123, "ghs_um", EXPIRA);
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer ghs_um"))
                .andRespond(withSuccess(pagina(2, repo(10, "Dono/App", true), repo(11, "dono/site", false)),
                        MediaType.APPLICATION_JSON));

        assertThat(client.listarRepositorios(123)).containsExactly(
                new RepoGithub(10, "dono/app", true), new RepoGithub(11, "dono/site", false));
        servidor.verify();
    }

    @Test
    void devePercorrerTodasAsPaginas() {
        esperarToken(123, "ghs_um", EXPIRA);
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andRespond(withSuccess(paginaDeIds(150, 1, 100), MediaType.APPLICATION_JSON));
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=2"))
                .andRespond(withSuccess(paginaDeIds(150, 101, 150), MediaType.APPLICATION_JSON));

        List<RepoGithub> repos = client.listarRepositorios(123);

        assertThat(repos).hasSize(150);
        assertThat(repos.get(149).id()).isEqualTo(150);
        servidor.verify();
    }

    @Test
    void instalacaoSemRepositoriosDeveDevolverListaVazia() {
        esperarToken(123, "ghs_um", EXPIRA);
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andRespond(withSuccess(pagina(0), MediaType.APPLICATION_JSON));

        assertThat(client.listarRepositorios(123)).isEmpty();
    }

    @Test
    void devePararNoLimiteDePaginasERegistrarAviso(CapturedOutput saida) {
        esperarToken(123, "ghs_um", EXPIRA);
        for (int p = 1; p <= GithubAppClient.MAX_PAGINAS; p++) {
            int inicio = (p - 1) * 100 + 1;
            servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=" + p))
                    .andRespond(withSuccess(paginaDeIds(5000, inicio, inicio + 99), MediaType.APPLICATION_JSON));
        }
        servidor.expect(never(), requestTo(API + "/installation/repositories?per_page=100&page=31"));

        assertThat(client.listarRepositorios(123)).hasSize(3000);
        assertThat(saida.getAll()).contains("lista truncada");
        servidor.verify();
    }

    @Test
    void tokenRecusadoNaListagemDeveInvalidarOCache() {
        esperarToken(123, "ghs_um", EXPIRA);
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        esperarToken(123, "ghs_dois", EXPIRA);
        servidor.expect(once(), requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andExpect(header("Authorization", "Bearer ghs_dois"))
                .andRespond(withSuccess(pagina(0), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.listarRepositorios(123)).isInstanceOf(GithubIndisponivelException.class);
        assertThat(client.listarRepositorios(123)).isEmpty();
        servidor.verify();
    }

    @Test
    void repositorioSemFullNameDeveVirarGithubIndisponivel() {
        esperarToken(123, "ghs_um", EXPIRA);
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andRespond(withSuccess("{\"total_count\":1,\"repositories\":[{\"id\":10}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.listarRepositorios(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void timeoutNaListagemDeveVirarGithubIndisponivel() {
        esperarToken(123, "ghs_um", EXPIRA);
        servidor.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andRespond(withException(new SocketTimeoutException("lento")));

        assertThatThrownBy(() -> client.listarRepositorios(123)).isInstanceOf(GithubIndisponivelException.class);
    }

    // ---- apoio ----

    private void esperarToken(long installationId, String token, String expiraEm) {
        servidor.expect(requestTo(API + "/app/installations/" + installationId + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"" + token + "\",\"expires_at\":\"" + expiraEm + "\"}",
                        MediaType.APPLICATION_JSON));
    }

    private static String repo(long id, String nome, boolean privado) {
        return "{\"id\":" + id + ",\"full_name\":\"" + nome + "\",\"private\":" + privado + "}";
    }

    private static String pagina(int total, String... repos) {
        return "{\"total_count\":" + total + ",\"repositories\":[" + String.join(",", repos) + "]}";
    }

    private static String paginaDeIds(int total, int de, int ate) {
        String repos = IntStream.rangeClosed(de, ate)
                .mapToObj(i -> repo(i, "dono/r" + i, false))
                .collect(Collectors.joining(","));
        return "{\"total_count\":" + total + ",\"repositories\":[" + repos + "]}";
    }

    static final class RelogioMutavel extends Clock {
        private Instant agora;

        RelogioMutavel(Instant agora) {
            this.agora = agora;
        }

        void avancar(Duration d) {
            agora = agora.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
