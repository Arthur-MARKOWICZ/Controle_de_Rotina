package com.controlerotina.integracao.google.client;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import static com.controlerotina.integracao.google.ChaveGoogleTeste.API;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.controlerotina.integracao.google.ChaveGoogleTeste;
import com.controlerotina.shared.exception.GoogleAcessoRevogadoException;
import com.controlerotina.shared.exception.GoogleCalendarNaoEncontradoException;
import com.controlerotina.shared.exception.GoogleIndisponivelException;

class GoogleCalendarClientTest {

    private static final String AT = "at-1";
    private static final String CAL = "cal123";
    private static final UUID TAREFA = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final String EVENTO = "11111111222233334444555555555555";
    private static final LocalDate DIA = LocalDate.of(2026, 12, 31);

    private MockRestServiceServer servidor;
    private GoogleCalendarClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        client = new GoogleCalendarClient(ChaveGoogleTeste.properties(), builder);
    }

    @Test
    void deveCriarEventoDeDiaInteiroSoComTituloEData() {
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events")).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + AT))
                .andExpect(jsonPath("$.id").value(EVENTO))
                .andExpect(jsonPath("$.summary").value("Pagar boleto"))
                .andExpect(jsonPath("$.start.date").value("2026-12-31"))
                .andExpect(jsonPath("$.end.date").value("2027-01-01"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.extendedProperties.private.tarefaId").value(TAREFA.toString()))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(client.criarEvento(AT, CAL, TAREFA, DIA, "Pagar boleto")).isTrue();
        servidor.verify();
    }

    @Test
    void deveCriarCalendarioDedicado() {
        servidor.expect(requestTo(API + "/calendars")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.summary").value("Controle de Rotina"))
                .andRespond(withSuccess("{\"id\":\"abc@group.calendar.google.com\"}", MediaType.APPLICATION_JSON));

        assertThat(client.criarCalendario(AT)).isEqualTo("abc@group.calendar.google.com");
    }

    @Test
    void conflito409NaCriacaoDeveDizerQueJaExistia() {
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events")).andRespond(withStatus(HttpStatus.CONFLICT));

        assertThat(client.criarEvento(AT, CAL, TAREFA, DIA, "x")).isFalse();
    }

    @Test
    void atualizarDeveMandarStatusConfirmed() {
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events/" + EVENTO)).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.status").value("confirmed"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(client.atualizarEvento(AT, CAL, TAREFA, DIA, "x")).isTrue();
    }

    @Test
    void apagarEvento404Ou410DeveContarComoApagado() {
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events/" + EVENTO)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events/" + EVENTO))
                .andRespond(withStatus(HttpStatus.GONE));
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events/" + EVENTO))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThat(client.apagarEvento(AT, CAL, TAREFA)).isFalse();
        assertThat(client.apagarEvento(AT, CAL, TAREFA)).isFalse();
        assertThat(client.apagarEvento(AT, CAL, TAREFA)).isTrue();
    }

    @Test
    void apagarCalendario404DeveContarComoApagado() {
        servidor.expect(requestTo(API + "/calendars/" + CAL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.apagarCalendario(AT, CAL)).isFalse();
    }

    @Test
    void listaVaziaDeveDevolverListaVazia() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith(API + "/calendars/" + CAL + "/events?")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.listarEventos(AT, CAL)).isEmpty();
    }

    @Test
    void listaPaginadaDeveJuntarAsPaginasEIgnorarEventosAlheiosECancelados() {
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events?maxResults=250&singleEvents=true"))
                .andRespond(withSuccess("""
                        {"items":[
                          {"summary":"Meu","start":{"date":"2026-12-31"},
                           "extendedProperties":{"private":{"tarefaId":"%s"}}},
                          {"summary":"Criado à mão","start":{"date":"2026-12-30"}}],
                         "nextPageToken":"p2"}""".formatted(TAREFA), MediaType.APPLICATION_JSON));
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events?maxResults=250&singleEvents=true&pageToken=p2"))
                .andRespond(withSuccess("""
                        {"items":[
                          {"status":"cancelled","extendedProperties":{"private":{"tarefaId":"%s"}}}]}"""
                        .formatted(UUID.randomUUID()), MediaType.APPLICATION_JSON));

        List<EventoGoogle> eventos = client.listarEventos(AT, CAL);

        assertThat(eventos).containsExactly(new EventoGoogle(TAREFA, DIA, "Meu"));
        servidor.verify();
    }

    @Test
    void status404NoCalendarioDeveLancarCalendarioNaoEncontrado() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith(API + "/calendars/" + CAL + "/events?")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.listarEventos(AT, CAL)).isInstanceOf(GoogleCalendarNaoEncontradoException.class);
        assertThatThrownBy(() -> client.criarEvento(AT, CAL, TAREFA, DIA, "x"))
                .isInstanceOf(GoogleCalendarNaoEncontradoException.class);
    }

    @Test
    void status429E503ETimeoutDevemLancarIndisponivel() {
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events")).andRespond(withException(new SocketTimeoutException()));

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> client.criarEvento(AT, CAL, TAREFA, DIA, "x"))
                    .isInstanceOf(GoogleIndisponivelException.class);
        }
    }

    @Test
    void status401DeveLancarAcessoRevogadoSemTokenNaMensagem() {
        servidor.expect(requestTo(API + "/calendars/" + CAL + "/events")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.criarEvento(AT, CAL, TAREFA, DIA, "x"))
                .isInstanceOf(GoogleAcessoRevogadoException.class)
                .hasMessageNotContaining(AT);
    }

    @Test
    void respostaDeCalendarioSemIdDeveLancarIndisponivel() {
        servidor.expect(requestTo(API + "/calendars")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.criarCalendario(AT)).isInstanceOf(GoogleIndisponivelException.class);
    }

    // ---------- ocupação da agenda principal ----------

    private static final Instant DE = Instant.parse("2026-12-01T03:00:00Z");
    private static final Instant ATE = Instant.parse("2027-01-01T03:00:00Z");
    private static final String PRIMARY = API + "/calendars/primary/events";

    private static String comHora(String extra) {
        return "{\"status\":\"confirmed\",\"start\":{\"dateTime\":\"2026-12-01T19:00:00-03:00\"},"
                + "\"end\":{\"dateTime\":\"2026-12-01T20:00:00-03:00\"}" + extra + "}";
    }

    private void responderPrimary(String corpo) {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith(PRIMARY)))
                .andRespond(withSuccess(corpo, MediaType.APPLICATION_JSON));
    }

    @Test
    void deveLerSoHorariosDaAgendaPrincipalSemPedirTitulo() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith(PRIMARY))).andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + AT))
                .andExpect(request -> {
                    String query = URLDecoder.decode(request.getURI().getRawQuery(), StandardCharsets.UTF_8);
                    assertThat(query).contains("singleEvents=true", "eventTypes=default", "eventTypes=focusTime",
                                    "eventTypes=outOfOffice", "eventTypes=fromGmail", "timeMin=", "timeMax=",
                                    "fields=items(status,transparency,start,end,attendees(self,responseStatus)),nextPageToken")
                            .doesNotContain("summary", "description", "workingLocation");
                    for (String par : query.split("&")) {
                        String[] kv = par.split("=", 2);
                        if (kv[0].equals("timeMin")) {
                            assertThat(OffsetDateTime.parse(kv[1]).toInstant()).isEqualTo(DE);
                        }
                        if (kv[0].equals("timeMax")) {
                            assertThat(OffsetDateTime.parse(kv[1]).toInstant()).isEqualTo(ATE);
                        }
                    }
                })
                .andRespond(withSuccess("{\"items\":[" + comHora("") + "]}", MediaType.APPLICATION_JSON));

        assertThat(client.listarCompromissos(AT, DE, ATE)).containsExactly(new CompromissoGoogle(
                Instant.parse("2026-12-01T22:00:00Z"), Instant.parse("2026-12-01T23:00:00Z")));
        servidor.verify();
    }

    @Test
    void diaInteiroLivreCanceladoERecusadoNaoContam() {
        responderPrimary("{\"items\":["
                + "{\"status\":\"confirmed\",\"start\":{\"date\":\"2026-12-01\"},\"end\":{\"date\":\"2026-12-02\"}},"
                + comHora(",\"transparency\":\"transparent\"") + ","
                + comHora("").replace("confirmed", "cancelled") + ","
                + comHora(",\"attendees\":[{\"self\":true,\"responseStatus\":\"declined\"}]")
                + "]}");

        assertThat(client.listarCompromissos(AT, DE, ATE)).isEmpty();
    }

    @Test
    void conviteSemRespostaTalvezOuRecusadoPorOutraPessoaConta() {
        responderPrimary("{\"items\":["
                + comHora(",\"attendees\":[{\"self\":true,\"responseStatus\":\"needsAction\"}]") + ","
                + comHora(",\"attendees\":[{\"self\":true,\"responseStatus\":\"tentative\"}]") + ","
                + comHora(",\"attendees\":[{\"responseStatus\":\"declined\"},"
                        + "{\"self\":true,\"responseStatus\":\"accepted\"}]")
                + "]}");

        assertThat(client.listarCompromissos(AT, DE, ATE)).hasSize(3);
    }

    @Test
    void deveJuntarAsPaginasDaAgendaPrincipal() {
        responderPrimary("{\"items\":[" + comHora("") + "],\"nextPageToken\":\"p2\"}");
        servidor.expect(requestTo(org.hamcrest.Matchers.containsString("pageToken=p2")))
                .andRespond(withSuccess("{\"items\":[" + comHora("") + "]}", MediaType.APPLICATION_JSON));

        assertThat(client.listarCompromissos(AT, DE, ATE)).hasSize(2);
        servidor.verify();
    }

    @Test
    void paginacaoTruncadaDeveContarComoFalha() {
        servidor.expect(org.springframework.test.web.client.ExpectedCount.times(GoogleCalendarClient.MAX_PAGINAS),
                        requestTo(org.hamcrest.Matchers.startsWith(PRIMARY)))
                .andRespond(withSuccess("{\"items\":[],\"nextPageToken\":\"mais\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.listarCompromissos(AT, DE, ATE))
                .isInstanceOf(GoogleIndisponivelException.class);
    }

    @Test
    void leituraCom401DeveSerAcessoRevogado() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith(PRIMARY)))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.listarCompromissos(AT, DE, ATE))
                .isInstanceOf(GoogleAcessoRevogadoException.class);
    }

    /** 404 na agenda principal não pode virar "calendário dedicado sumiu" (que recriaria o calendário). */
    @Test
    void leituraCom403404429Ou500DeveSerGoogleIndisponivel() {
        for (HttpStatus status : List.of(HttpStatus.FORBIDDEN, HttpStatus.NOT_FOUND,
                HttpStatus.TOO_MANY_REQUESTS, HttpStatus.INTERNAL_SERVER_ERROR)) {
            servidor.reset();
            servidor.expect(requestTo(org.hamcrest.Matchers.startsWith(PRIMARY))).andRespond(withStatus(status));

            assertThatThrownBy(() -> client.listarCompromissos(AT, DE, ATE))
                    .as(status.toString()).isInstanceOf(GoogleIndisponivelException.class);
        }
    }

    @Test
    void leituraComCorpoMalformadoOuTimeoutDeveSerGoogleIndisponivel() {
        responderPrimary("isto não é json");
        assertThatThrownBy(() -> client.listarCompromissos(AT, DE, ATE))
                .isInstanceOf(GoogleIndisponivelException.class);

        servidor.reset();
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith(PRIMARY)))
                .andRespond(withException(new SocketTimeoutException()));
        assertThatThrownBy(() -> client.listarCompromissos(AT, DE, ATE))
                .isInstanceOf(GoogleIndisponivelException.class);
    }
}
