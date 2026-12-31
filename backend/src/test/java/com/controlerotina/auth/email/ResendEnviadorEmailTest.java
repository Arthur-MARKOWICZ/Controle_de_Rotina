package com.controlerotina.auth.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;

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

@ExtendWith(OutputCaptureExtension.class)
class ResendEnviadorEmailTest {

    private static final String URL = EmailProperties.RESEND_URL_PADRAO;
    private static final String TOKEN = "tok-secreto-ABC123";
    private static final String LINK = "https://app.x.com/redefinir-senha#token=" + TOKEN;

    private MockRestServiceServer servidor;
    private ResendEnviadorEmail enviador;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        enviador = new ResendEnviadorEmail(
                new EmailProperties("re_chave", "Rotina <no-reply@x.com>", "https://app.x.com", null), builder);
    }

    @Test
    void deveEnviarComBearerRemetenteDestinatarioELink() {
        servidor.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer re_chave"))
                .andExpect(jsonPath("$.from").value("Rotina <no-reply@x.com>"))
                .andExpect(jsonPath("$.to[0]").value("ana@x.com"))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString(LINK)))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString(LINK)))
                .andRespond(withSuccess("{\"id\":\"1\"}", MediaType.APPLICATION_JSON));

        enviador.enviarRedefinicaoSenha("ana@x.com", "Ana", LINK);

        servidor.verify();
    }

    @Test
    void deveEscaparONomeNoHtml() {
        servidor.expect(requestTo(URL))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString("&lt;b&gt;Ana")))
                .andRespond(withSuccess());

        enviador.enviarRedefinicaoSenha("ana@x.com", "<b>Ana", LINK);

        servidor.verify();
    }

    @Test
    void naoDevePropagar4xxENaoDeveLogarOToken(CapturedOutput output) {
        servidor.expect(requestTo(URL)).andRespond(
                withStatus(HttpStatus.UNPROCESSABLE_ENTITY).body("{\"message\":\"" + LINK + "\"}")
                        .contentType(MediaType.APPLICATION_JSON));

        assertThatCode(() -> enviador.enviarRedefinicaoSenha("ana@x.com", "Ana", LINK)).doesNotThrowAnyException();

        assertThat(output.getAll()).contains("status 422").doesNotContain(TOKEN).doesNotContain("re_chave");
    }

    @Test
    void naoDevePropagar5xxENaoDeveLogarOToken(CapturedOutput output) {
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatCode(() -> enviador.enviarRedefinicaoSenha("ana@x.com", "Ana", LINK)).doesNotThrowAnyException();

        assertThat(output.getAll()).contains("status 502").doesNotContain(TOKEN);
    }

    @Test
    void naoDevePropagarTimeoutENaoDeveLogarOToken(CapturedOutput output) {
        servidor.expect(requestTo(URL)).andRespond(withException(new SocketTimeoutException("read timed out " + LINK)));

        assertThatCode(() -> enviador.enviarRedefinicaoSenha("ana@x.com", "Ana", LINK)).doesNotThrowAnyException();

        assertThat(output.getAll()).contains("Falha ao enviar").doesNotContain(TOKEN);
    }

    @Test
    void naoDevePropagar401DeChaveInvalida(CapturedOutput output) {
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatCode(() -> enviador.enviarRedefinicaoSenha("ana@x.com", "Ana", LINK)).doesNotThrowAnyException();

        assertThat(output.getAll()).contains("status 401").doesNotContain("re_chave");
    }

    @Test
    void logEnviadorDeveApenasLogarOLinkSemLancar(CapturedOutput output) {
        assertThatCode(() -> new LogEnviadorEmail(true).enviarRedefinicaoSenha("ana@x.com", "Ana", LINK))
                .doesNotThrowAnyException();

        assertThat(output.getAll()).contains("ana@x.com").contains(LINK);
    }

    private static final String LINK_CONFIRMACAO = "https://app.x.com/confirmar-email#token=" + TOKEN;

    @Test
    void deveEnviarAConfirmacaoComLinkEOrientacaoParaIgnorar() {
        servidor.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.to[0]").value("ana@x.com"))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString(LINK_CONFIRMACAO)))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString("ignore")))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString(LINK_CONFIRMACAO)))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString("ignore")))
                .andRespond(withSuccess("{\"id\":\"1\"}", MediaType.APPLICATION_JSON));

        enviador.enviarVerificacaoEmail("ana@x.com", "Ana", LINK_CONFIRMACAO);

        servidor.verify();
    }

    @Test
    void deveEscaparONomeNoHtmlDaConfirmacao() {
        servidor.expect(requestTo(URL))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString("&lt;b&gt;Ana")))
                .andRespond(withSuccess());

        enviador.enviarVerificacaoEmail("ana@x.com", "<b>Ana", LINK_CONFIRMACAO);

        servidor.verify();
    }

    @Test
    void naoDevePropagarFalhaNaConfirmacaoENaoDeveLogarOToken(CapturedOutput output) {
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatCode(() -> enviador.enviarVerificacaoEmail("ana@x.com", "Ana", LINK_CONFIRMACAO))
                .doesNotThrowAnyException();

        assertThat(output.getAll()).contains("status 502").doesNotContain(TOKEN).doesNotContain("re_chave");
    }

    @Test
    void naoDevePropagarTimeoutNaConfirmacaoENaoDeveLogarOToken(CapturedOutput output) {
        servidor.expect(requestTo(URL))
                .andRespond(withException(new SocketTimeoutException("read timed out " + LINK_CONFIRMACAO)));

        assertThatCode(() -> enviador.enviarVerificacaoEmail("ana@x.com", "Ana", LINK_CONFIRMACAO))
                .doesNotThrowAnyException();

        assertThat(output.getAll()).contains("Falha ao enviar").doesNotContain(TOKEN);
    }

    @Test
    void configDeveEscolherLogSemChaveEResendComChave() {
        EmailConfig config = new EmailConfig();

        assertThat(config.enviadorEmail(new EmailProperties("", null, null, null), RestClient.builder(), new org.springframework.mock.env.MockEnvironment()))
                .isInstanceOf(LogEnviadorEmail.class);
        assertThat(config.enviadorEmail(
                new EmailProperties("k", "a@x.com", "https://x.com", null), RestClient.builder(),
                new org.springframework.mock.env.MockEnvironment()))
                .isInstanceOf(ResendEnviadorEmail.class);
    }
}
