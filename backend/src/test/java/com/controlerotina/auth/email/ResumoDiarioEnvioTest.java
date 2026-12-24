package com.controlerotina.auth.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class ResumoDiarioEnvioTest {

    private static final String URL = EmailProperties.RESEND_URL_PADRAO;
    private static final LocalDate HOJE = LocalDate.of(2026, 12, 22);
    private static final String SEGREDO = "Consulta sigilosa";

    private MockRestServiceServer servidor;
    private ResendEnviadorEmail enviador;
    private JsonNode enviado;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        enviador = new ResendEnviadorEmail(
                new EmailProperties("re_chave", "Rotina <no-reply@x.com>", "https://app.x.com/", null), builder);
    }

    @Test
    void deveEnviarBlocosNaOrdemEAtrasosEmHtmlETexto() {
        enviar(resumo(false, List.of(bloco("Primeiro", 90), bloco("Segundo", 45)), List.of("Imposto")));

        assertThat(enviado.get("from").asString()).isEqualTo("Rotina <no-reply@x.com>");
        assertThat(enviado.get("to").get(0).asString()).isEqualTo("ana@x.com");
        assertThat(enviado.get("subject").asString()).isNotBlank();
        for (String corpo : List.of(html(), texto())) {
            assertThat(corpo).contains("22/12", "45 min", "Imposto").containsSubsequence("Primeiro", "Segundo")
                    .doesNotContainIgnoringCase("aprovação");
        }
    }

    @Test
    void planoNaoAprovadoDeveAvisarQueAguardaAprovacao() {
        enviar(resumo(true, List.of(bloco("Tarefa", 30)), List.of()));

        assertThat(html()).containsIgnoringCase("aprovação");
        assertThat(texto()).containsIgnoringCase("aprovação");
    }

    @Test
    void soBlocosNaoDeveFalarDeAtrasos() {
        enviar(resumo(false, List.of(bloco("Tarefa", 30)), List.of()));

        assertThat(texto()).contains("Tarefa").doesNotContainIgnoringCase("atrasad");
        assertThat(html()).doesNotContainIgnoringCase("atrasad");
    }

    @Test
    void soAtrasosNaoDeveTrazerDuracaoNemAvisoDeAprovacao() {
        enviar(resumo(false, List.of(), List.of("Imposto")));

        assertThat(texto()).contains("Imposto").containsIgnoringCase("atrasad")
                .doesNotContain(" min").doesNotContainIgnoringCase("aprovação");
    }

    @Test
    void dezAtrasosDevemSerListadosSemContagemDeRestantes() {
        enviar(resumo(false, List.of(), atrasos(10)));

        assertThat(texto()).contains("Atraso 01", "Atraso 10").doesNotContainIgnoringCase("mais ");
    }

    @Test
    void maisDeDezAtrasosDevemListarOsDezPrimeirosEInformarQuantosFaltam() {
        enviar(resumo(false, List.of(), atrasos(13)));

        for (String corpo : List.of(html(), texto())) {
            assertThat(corpo).contains("Atraso 01", "Atraso 10", "mais 3")
                    .doesNotContain("Atraso 11", "Atraso 13");
        }
    }

    @Test
    void deveEscaparHtmlERemoverQuebrasDeLinhaDosTitulos() {
        enviar(resumo(false, List.of(bloco("<b>A & B</b>\r\nfim", 30)), List.of("x > y\ninjetado")));

        assertThat(html()).contains("&lt;b&gt;A &amp; B&lt;/b&gt;", "x &gt; y").doesNotContain("<b>A");
        assertThat(texto()).contains("<b>A & B</b>", "x > y")
                .doesNotContain("\nfim", "\ninjetado", "\r");
    }

    @Test
    void deveIndicarOndeDesligar() {
        enviar(resumo(false, List.of(bloco("Tarefa", 30)), List.of()));

        assertThat(html()).contains("https://app.x.com/perfil/conta");
        assertThat(texto()).contains("https://app.x.com/perfil/conta");
    }

    @ParameterizedTest
    @ValueSource(ints = {422, 500})
    void recusaDoProvedorNaoDevePropagarNemLogarConteudo(int status, CapturedOutput output) {
        servidor.expect(requestTo(URL))
                .andRespond(withStatus(HttpStatus.valueOf(status)).body("{\"message\":\"" + SEGREDO + "\"}"));

        assertThatCode(() -> enviador.enviarResumoDiario("ana@x.com", "Ana", sigiloso())).doesNotThrowAnyException();

        servidor.verify();
        assertThat(output.getAll()).contains("status " + status).doesNotContain(SEGREDO, "re_chave");
    }

    @Test
    void timeoutNaoDevePropagarNemLogarConteudo(CapturedOutput output) {
        servidor.expect(requestTo(URL)).andRespond(withException(new SocketTimeoutException("timeout " + SEGREDO)));

        assertThatCode(() -> enviador.enviarResumoDiario("ana@x.com", "Ana", sigiloso())).doesNotThrowAnyException();

        assertThat(output.getAll()).contains("Falha ao enviar")
                .doesNotContain(SEGREDO);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void logEnviadorNaoDeveLogarOConteudo(boolean logarLink, CapturedOutput output) {
        assertThatCode(() -> new LogEnviadorEmail(logarLink).enviarResumoDiario("ana@x.com", "Ana", sigiloso()))
                .doesNotThrowAnyException();

        assertThat(output.getAll()).doesNotContain(SEGREDO);
    }

    private void enviar(ResumoDiario resumo) {
        servidor.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer re_chave"))
                .andExpect(req -> enviado = JsonMapper.builder().build()
                        .readTree(((MockClientHttpRequest) req).getBodyAsString()))
                .andRespond(withSuccess());
        enviador.enviarResumoDiario("ana@x.com", "Ana", resumo);
        servidor.verify();
    }

    private String html() {
        return enviado.get("html").asString();
    }

    private String texto() {
        return enviado.get("text").asString();
    }

    private static ResumoDiario resumo(boolean aguardando, List<ResumoDiario.Bloco> blocos, List<String> atrasadas) {
        return new ResumoDiario(HOJE, aguardando, blocos, atrasadas);
    }

    private static ResumoDiario sigiloso() {
        return resumo(false, List.of(bloco(SEGREDO, 30)), List.of(SEGREDO));
    }

    private static ResumoDiario.Bloco bloco(String titulo, int minutos) {
        return new ResumoDiario.Bloco(titulo, minutos);
    }

    private static List<String> atrasos(int quantos) {
        return IntStream.rangeClosed(1, quantos).mapToObj(i -> "Atraso %02d".formatted(i)).toList();
    }
}
