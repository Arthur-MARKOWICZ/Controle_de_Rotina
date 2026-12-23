package com.controlerotina.integracao.slack.client;

import static com.controlerotina.integracao.slack.SlackFalso.enviado;
import static com.controlerotina.integracao.slack.SlackFalso.erro;
import static com.controlerotina.integracao.slack.SlackFalso.json;
import static com.controlerotina.integracao.slack.SlackFalso.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;

import java.net.SocketTimeoutException;
import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import com.controlerotina.integracao.slack.ChaveSlackTeste;
import com.controlerotina.integracao.slack.SlackFalso;
import com.controlerotina.integracao.slack.SlackProperties;
import com.controlerotina.shared.exception.IntegracaoSlackIndisponivelException;
import com.controlerotina.shared.exception.SlackAcessoRevogadoException;
import com.controlerotina.shared.exception.SlackCanalRecusadoException;
import com.controlerotina.shared.exception.SlackCodigoInvalidoException;
import com.controlerotina.shared.exception.SlackIndisponivelException;
import com.controlerotina.shared.exception.SlackLimiteException;

@ExtendWith(OutputCaptureExtension.class)
class SlackClientTest {

    private final SlackFalso slack = new SlackFalso();
    private final SlackClient client = new SlackClient(ChaveSlackTeste.properties(), slack.builder);

    @Test
    void urlDeAutorizacaoPedeSoChatWriteEMandaState() {
        URI url = URI.create(client.urlAutorizacao("estado.assinado"));

        var params = UriComponentsBuilder.fromUri(url).build().getQueryParams();
        assertThat(url.toString()).startsWith(ChaveSlackTeste.AUTHORIZE + "?");
        assertThat(java.net.URLDecoder.decode(params.getFirst("scope"), java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo("chat:write");
        assertThat(url.getQuery()).contains("state=estado.assinado", "client_id=cid-slack")
                .doesNotContain("segredo-slack");
    }

    @Test
    void deveTrocarCodigoPeloAcessoSemExporToken() {
        AcessoSlack acesso = client.trocarCodigo("cod-1");

        assertThat(acesso.botToken()).isEqualTo("xoxb-token-secreto");
        assertThat(acesso.teamId()).isEqualTo("T12345678");
        assertThat(acesso.slackUserId()).isEqualTo("U11111111");
        assertThat(acesso.toString()).doesNotContain("xoxb-token-secreto");
        assertThat(slack.chamadas.getFirst().url()).isEqualTo(ChaveSlackTeste.API + "/oauth.v2.access");
        assertThat(slack.chamadas.getFirst().corpo()).contains("code=cod-1");
    }

    @Test
    void deveEnviarMensagemComBearerEDevolverOIdDoCanal() {
        slack.resposta = c -> enviado("C0123456789");

        String canalId = client.enviarMensagem("xoxb-1", "#time", "olá");

        assertThat(canalId).isEqualTo("C0123456789");
        var chamada = slack.mensagens().getFirst();
        assertThat(chamada.url()).isEqualTo(ChaveSlackTeste.API + "/chat.postMessage");
        assertThat(chamada.autorizacao()).isEqualTo("Bearer xoxb-1");
        assertThat(chamada.canal()).isEqualTo("#time");
        assertThat(chamada.texto()).isEqualTo("olá");
    }

    @Test
    void okFalseNaTrocaDoCodigoDeveLancarCodigoInvalido() {
        slack.resposta = c -> erro("invalid_code");

        assertThatThrownBy(() -> client.trocarCodigo("cod-usado")).isInstanceOf(SlackCodigoInvalidoException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"ok\":true,\"team\":{\"id\":\"T1\"},\"authed_user\":{\"id\":\"U1\"}}",
            "{\"ok\":true,\"access_token\":\"x\",\"authed_user\":{\"id\":\"U1\"}}",
            "{\"ok\":true,\"access_token\":\"x\",\"team\":{\"id\":\"T1\"}}",
            "{\"ok\":true,\"access_token\":\"x\",\"team\":{\"id\":\"T1\"},\"authed_user\":{}}"
    })
    void respostaDoOAuthSemTokenTimeOuUsuarioDeveFalhar(String corpo) {
        slack.resposta = c -> json(corpo);

        assertThatThrownBy(() -> client.trocarCodigo("cod-1")).isInstanceOf(SlackCodigoInvalidoException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"token_revoked", "invalid_auth", "account_inactive"})
    void errosDeCredencialDevemLancarAcessoRevogado(String codigo) {
        slack.resposta = c -> erro(codigo);

        assertThatThrownBy(() -> client.enviarMensagem("xoxb-1", "#time", "x"))
                .isInstanceOf(SlackAcessoRevogadoException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not_in_channel", "channel_not_found", "is_archived"})
    void errosDeCanalDevemLancarCanalRecusadoComOCodigo(String codigo) {
        slack.resposta = c -> erro(codigo);

        assertThatThrownBy(() -> client.enviarMensagem("xoxb-1", "#time", "x"))
                .isInstanceOfSatisfying(SlackCanalRecusadoException.class,
                        e -> assertThat(e.getErro()).isEqualTo(codigo));
    }

    @Test
    void limiteDeTaxaDeveLancarLimite() {
        slack.resposta = c -> status(HttpStatus.TOO_MANY_REQUESTS);

        assertThatThrownBy(() -> client.enviarMensagem("xoxb-1", "#time", "x")).isInstanceOf(SlackLimiteException.class);
    }

    @Test
    void status500DeveLancarIndisponivelSemSegredoNoLog(CapturedOutput saida) {
        slack.resposta = c -> status(HttpStatus.INTERNAL_SERVER_ERROR);

        assertThatThrownBy(() -> client.trocarCodigo("cod-1")).isInstanceOf(SlackIndisponivelException.class);
        assertThat(saida.getAll()).doesNotContain("segredo-slack").doesNotContain("cod-1");
    }

    @Test
    void timeoutDeveLancarIndisponivel() {
        slack.resposta = c -> withException(new SocketTimeoutException());

        assertThatThrownBy(() -> client.enviarMensagem("xoxb-1", "#time", "x"))
                .isInstanceOf(SlackIndisponivelException.class);
    }

    @Test
    void jsonInvalidoDeveLancarIndisponivel() {
        slack.resposta = c -> json("{isto nao e json");

        assertThatThrownBy(() -> client.enviarMensagem("xoxb-1", "#time", "x"))
                .isInstanceOf(SlackIndisponivelException.class);
    }

    @Test
    void semConfiguracaoNaoDeveChamarOSlack() {
        SlackClient semConfig = new SlackClient(new SlackProperties(null, null, null, null, null, null),
                RestClient.builder());

        assertThat(semConfig.disponivel()).isFalse();
        assertThatThrownBy(() -> semConfig.urlAutorizacao("s")).isInstanceOf(IntegracaoSlackIndisponivelException.class);
        assertThatThrownBy(() -> semConfig.trocarCodigo("c")).isInstanceOf(IntegracaoSlackIndisponivelException.class);
    }
}
