package com.controlerotina.integracao.github.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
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
import com.controlerotina.shared.exception.PermissaoGithubAusenteException;

/** Chamadas com o token da instalação usadas para criar issue a partir da tarefa (#106). */
@ExtendWith(OutputCaptureExtension.class)
class GithubAppClientIssueTest {

    private static final Instant AGORA = Instant.parse("2026-11-26T03:00:00Z");
    private static final String API = "https://api.github.test";
    private static final String EXPIRA = "2026-11-26T04:00:00Z";
    private static final String ISSUE_42 =
            "{\"id\":90042,\"number\":42,\"html_url\":\"https://github.com/dono/app/issues/42\",\"state\":\"open\"}";

    private MockRestServiceServer servidor;
    private GithubAppClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(false).build();
        GithubAppProperties props = new GithubAppProperties(
                "4242", "controle-rotina", ChavesGithubTeste.pemPkcs8(), null, API);
        client = new GithubAppClient(props, Clock.fixed(AGORA, ZoneOffset.UTC), builder);
    }

    // ---- buscarRepositorio ----

    @Test
    void deveBuscarRepositorioComTokenDaInstalacao() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer ghs_um"))
                .andRespond(withSuccess("{\"id\":10,\"full_name\":\"dono/app\",\"private\":true}", MediaType.APPLICATION_JSON));

        assertThat(client.buscarRepositorio(123, "dono/app")).isEqualTo(new RepoGithub(10, "dono/app", true));
        servidor.verify();
    }

    @Test
    void deveNormalizarFullNameDoRepositorio() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app"))
                .andRespond(withSuccess("{\"id\":10,\"full_name\":\"Dono/App-Novo\",\"private\":false}", MediaType.APPLICATION_JSON));

        RepoGithub repo = client.buscarRepositorio(123, "dono/app");

        assertThat(repo.nome()).isEqualTo("dono/app-novo");
        assertThat(repo.privado()).isFalse();
    }

    @Test
    void tokenRecusadoAoBuscarRepoDeveInvalidarOCache() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        esperarToken("ghs_dois");
        servidor.expect(once(), requestTo(API + "/repos/dono/app"))
                .andExpect(header("Authorization", "Bearer ghs_dois"))
                .andRespond(withSuccess("{\"id\":10,\"full_name\":\"dono/app\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.buscarRepositorio(123, "dono/app")).isInstanceOf(GithubIndisponivelException.class);
        assertThat(client.buscarRepositorio(123, "dono/app").id()).isEqualTo(10);
        servidor.verify();
    }

    @Test
    void recusa403AoBuscarRepoDeveVirarPermissaoAusente() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app")).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.buscarRepositorio(123, "dono/app"))
                .isInstanceOf(PermissaoGithubAusenteException.class);
    }

    @Test
    void repoForaDaInstalacaoDeveVirarGithubIndisponivel() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.buscarRepositorio(123, "dono/app"))
                .isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void repoSemIdDeveVirarGithubIndisponivel() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app"))
                .andRespond(withSuccess("{\"full_name\":\"dono/app\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.buscarRepositorio(123, "dono/app"))
                .isInstanceOf(GithubIndisponivelException.class);
    }

    // ---- criarIssue ----

    @Test
    void deveCriarIssueComTituloECorpo() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer ghs_um"))
                .andExpect(content().json("{\"title\":\"Corrigir login\",\"body\":\"Ver sessão\"}", true))
                .andRespond(withSuccess(ISSUE_42, MediaType.APPLICATION_JSON));

        assertThat(client.criarIssue(123, "dono/app", "Corrigir login", "Ver sessão"))
                .isEqualTo(new IssueCriada(90_042L, 42, "https://github.com/dono/app/issues/42"));
        servidor.verify();
    }

    @Test
    void corpoVazioDeveSerOmitido() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues"))
                .andExpect(content().json("{\"title\":\"Corrigir login\"}", true))
                .andRespond(withSuccess(ISSUE_42, MediaType.APPLICATION_JSON));

        assertThat(client.criarIssue(123, "dono/app", "Corrigir login", "").numero()).isEqualTo(42);
        servidor.verify();
    }

    @Test
    void tituloComAcentoEEmojiDeveChegarIntacto() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues"))
                .andExpect(content().json("{\"title\":\"Ação 🚀 já\"}", true))
                .andRespond(withSuccess(ISSUE_42, MediaType.APPLICATION_JSON));

        client.criarIssue(123, "dono/app", "Ação 🚀 já", null);
        servidor.verify();
    }

    @Test
    void deveReaproveitarTokenEntreBuscaECriacao() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app"))
                .andRespond(withSuccess("{\"id\":10,\"full_name\":\"dono/app\"}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo(API + "/repos/dono/app/issues"))
                .andExpect(header("Authorization", "Bearer ghs_um"))
                .andRespond(withSuccess(ISSUE_42, MediaType.APPLICATION_JSON));

        client.buscarRepositorio(123, "dono/app");
        client.criarIssue(123, "dono/app", "T", "");
        servidor.verify();
    }

    @Test
    void recusa403AoCriarDeveVirarPermissaoAusente() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues")).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.criarIssue(123, "dono/app", "T", ""))
                .isInstanceOf(PermissaoGithubAusenteException.class)
                .satisfies(e -> assertThat(((PermissaoGithubAusenteException) e).getBody().getTitle())
                        .isEqualTo("Permissão do GitHub ausente"));
    }

    @Test
    void issuesDesativadasDevemVirarGithubIndisponivel() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues")).andRespond(withStatus(HttpStatus.GONE));

        assertThatThrownBy(() -> client.criarIssue(123, "dono/app", "T", ""))
                .isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void issueSemNumeroOuUrlDeveVirarGithubIndisponivel() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues"))
                .andRespond(withSuccess("{\"id\":90042,\"number\":42}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.criarIssue(123, "dono/app", "T", ""))
                .isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void issueSemIdDeveVirarGithubIndisponivel() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues"))
                .andRespond(withSuccess(
                        "{\"number\":42,\"html_url\":\"https://github.com/dono/app/issues/42\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.criarIssue(123, "dono/app", "T", ""))
                .isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void timeoutAoCriarDeveVirarGithubIndisponivel() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues"))
                .andRespond(withException(new SocketTimeoutException("lento")));

        assertThatThrownBy(() -> client.criarIssue(123, "dono/app", "T", ""))
                .isInstanceOf(GithubIndisponivelException.class);
    }

    @Test
    void tokenNaoDeveAparecerNoLogQuandoACriacaoFalha(CapturedOutput saida) {
        esperarToken("ghs_segredo");
        servidor.expect(requestTo(API + "/repos/dono/app/issues")).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.criarIssue(123, "dono/app", "T", ""))
                .isInstanceOf(PermissaoGithubAusenteException.class);
        assertThat(saida.getAll()).doesNotContain("ghs_segredo");
    }

    @Test
    void nomeSemBarraDeveSerRecusadoSemChamarOGithub() {
        assertThatThrownBy(() -> client.criarIssue(123, "donoapp", "T", ""))
                .isInstanceOf(IllegalArgumentException.class);
        servidor.verify();
    }

    // ---- fecharIssue ----

    @Test
    void deveFecharIssueComoNaoPlanejada() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues/42"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(content().json("{\"state\":\"closed\",\"state_reason\":\"not_planned\"}", true))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        client.fecharIssue(123, "dono/app", 42);
        servidor.verify();
    }

    @Test
    void falhaAoFecharDeveVirarGithubIndisponivel() {
        esperarToken("ghs_um");
        servidor.expect(requestTo(API + "/repos/dono/app/issues/42")).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> client.fecharIssue(123, "dono/app", 42))
                .isInstanceOf(GithubIndisponivelException.class);
    }

    private void esperarToken(String token) {
        servidor.expect(requestTo(API + "/app/installations/123/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"" + token + "\",\"expires_at\":\"" + EXPIRA + "\"}",
                        MediaType.APPLICATION_JSON));
    }
}
