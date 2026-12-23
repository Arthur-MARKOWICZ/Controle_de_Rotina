package com.controlerotina.integracao.google.client;

import static com.controlerotina.integracao.google.ChaveGoogleTeste.REVOKE;
import static com.controlerotina.integracao.google.ChaveGoogleTeste.TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.net.URI;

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
import org.springframework.web.util.UriComponentsBuilder;

import com.controlerotina.integracao.google.ChaveGoogleTeste;
import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.shared.exception.CodigoAutorizacaoInvalidoException;
import com.controlerotina.shared.exception.GoogleAcessoRevogadoException;
import com.controlerotina.shared.exception.GoogleIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGoogleIndisponivelException;

@ExtendWith(OutputCaptureExtension.class)
class GoogleOAuthClientTest {

    private static final String SEGREDO = "segredo-do-cliente";

    private MockRestServiceServer servidor;
    private GoogleOAuthClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        client = new GoogleOAuthClient(ChaveGoogleTeste.properties(), builder);
    }

    @Test
    void deveMontarUrlDeConsentimentoComEscopoOfflineEState() {
        URI url = URI.create(client.urlConsentimento("estado.assinado", false));

        assertThat(url.getHost()).isEqualTo("accounts.google.test");
        var params = UriComponentsBuilder.fromUri(url).build().getQueryParams();
        assertThat(java.net.URLDecoder.decode(params.getFirst("scope"), java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo("https://www.googleapis.com/auth/calendar.app.created");
        assertThat(url.getQuery()).contains("access_type=offline", "prompt=consent", "response_type=code",
                "state=estado.assinado", "client_id=cid-123");
        assertThat(url.getQuery()).doesNotContain(SEGREDO);
    }

    @Test
    void deveTrocarCodigoPorTokens() {
        servidor.expect(requestTo(TOKEN)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=authorization_code")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("code=cod-1")))
                .andRespond(withSuccess("{\"access_token\":\"at-1\",\"refresh_token\":\"rt-1\",\"expires_in\":3599}",
                        MediaType.APPLICATION_JSON));

        TokensGoogle tokens = client.trocarCodigo("cod-1");

        assertThat(tokens.accessToken()).isEqualTo("at-1");
        assertThat(tokens.refreshToken()).isEqualTo("rt-1");
        assertThat(tokens.toString()).doesNotContain("rt-1").doesNotContain("at-1");
        servidor.verify();
    }

    @Test
    void deveRenovarAccessToken() {
        servidor.expect(requestTo(TOKEN))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=refresh_token")))
                .andRespond(withSuccess("{\"access_token\":\"at-2\"}", MediaType.APPLICATION_JSON));

        assertThat(client.renovarAccessToken("rt-1")).isEqualTo("at-2");
    }

    @Test
    void trocaSemRefreshTokenDeveLancarCodigoInvalido() {
        servidor.expect(requestTo(TOKEN))
                .andRespond(withSuccess("{\"access_token\":\"at-1\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.trocarCodigo("cod-1")).isInstanceOf(CodigoAutorizacaoInvalidoException.class);
    }

    @Test
    void revogarComStatus400JaRevogadoDeveSerTolerado() {
        servidor.expect(requestTo(REVOKE)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string("token=rt-1"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        client.revogar("rt-1");

        servidor.verify();
    }

    @Test
    void respostaJsonMalformadaDeveLancarIndisponivel() {
        servidor.expect(requestTo(TOKEN)).andRespond(withSuccess("{isto nao e json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.renovarAccessToken("rt-1")).isInstanceOf(GoogleIndisponivelException.class);
    }

    @Test
    void invalidGrantNaRenovacaoDeveLancarAcessoRevogado(CapturedOutput saida) {
        servidor.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"invalid_grant\"}"));

        assertThatThrownBy(() -> client.renovarAccessToken("rt-secreto"))
                .isInstanceOf(GoogleAcessoRevogadoException.class)
                .hasMessageNotContaining("rt-secreto");
        assertThat(saida.getAll()).doesNotContain("rt-secreto").doesNotContain(SEGREDO);
    }

    @Test
    void renovacaoComStatus401DeveLancarAcessoRevogado() {
        servidor.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.renovarAccessToken("rt-1")).isInstanceOf(GoogleAcessoRevogadoException.class);
    }

    @Test
    void invalidGrantNaTrocaDoCodigoDeveLancarCodigoInvalido() {
        servidor.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"invalid_grant\"}"));

        assertThatThrownBy(() -> client.trocarCodigo("cod-usado")).isInstanceOf(CodigoAutorizacaoInvalidoException.class);
    }

    @Test
    void status500DeveLancarIndisponivelSemSegredoNoLog(CapturedOutput saida) {
        servidor.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"rt-no-corpo\"}"));

        assertThatThrownBy(() -> client.trocarCodigo("cod-1"))
                .isInstanceOf(GoogleIndisponivelException.class);
        assertThat(saida.getAll()).doesNotContain(SEGREDO).doesNotContain("rt-no-corpo").doesNotContain("cod-1");
    }

    @Test
    void timeoutDeveLancarIndisponivel() {
        servidor.expect(requestTo(TOKEN)).andRespond(withException(new SocketTimeoutException()));

        assertThatThrownBy(() -> client.renovarAccessToken("rt-1")).isInstanceOf(GoogleIndisponivelException.class);
    }

    @Test
    void revogarComStatus500DeveLancarIndisponivel() {
        servidor.expect(requestTo(REVOKE)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.revogar("rt-1")).isInstanceOf(GoogleIndisponivelException.class);
    }

    @Test
    void semConfiguracaoDeveLancarIntegracaoIndisponivelSemChamarOGoogle() {
        GoogleOAuthClient semConfig = new GoogleOAuthClient(
                new GoogleCalendarProperties(null, null, null, null, null, null, null, null), RestClient.builder());

        assertThat(semConfig.disponivel()).isFalse();
        assertThatThrownBy(() -> semConfig.urlConsentimento("s", false)).isInstanceOf(IntegracaoGoogleIndisponivelException.class);
        assertThatThrownBy(() -> semConfig.trocarCodigo("c")).isInstanceOf(IntegracaoGoogleIndisponivelException.class);
    }

    @Test
    void urlComLeituraDaAgendaDevePedirOsDoisEscopos() {
        URI url = URI.create(client.urlConsentimento("s", true));

        var params = UriComponentsBuilder.fromUri(url).build().getQueryParams();
        assertThat(java.net.URLDecoder.decode(params.getFirst("scope"), java.nio.charset.StandardCharsets.UTF_8)
                .split(" ")).containsExactlyInAnyOrder(
                        "https://www.googleapis.com/auth/calendar.app.created",
                        "https://www.googleapis.com/auth/calendar.events.owned.readonly");
    }

    @Test
    void trocaDeveDevolverOEscopoConcedidoPeloGoogle() {
        String escopo = "https://www.googleapis.com/auth/calendar.app.created "
                + "https://www.googleapis.com/auth/calendar.events.owned.readonly";
        servidor.expect(requestTo(TOKEN)).andRespond(withSuccess(
                "{\"access_token\":\"at-1\",\"refresh_token\":\"rt-1\",\"scope\":\"" + escopo + "\"}",
                MediaType.APPLICATION_JSON));

        assertThat(client.trocarCodigo("cod-1").scope()).isEqualTo(escopo);
    }
}
