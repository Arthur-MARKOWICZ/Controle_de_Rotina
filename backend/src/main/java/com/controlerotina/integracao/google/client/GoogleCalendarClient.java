package com.controlerotina.integracao.google.client;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.client.RestClient;

import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.shared.exception.GoogleAcessoRevogadoException;
import com.controlerotina.shared.exception.GoogleCalendarNaoEncontradoException;
import com.controlerotina.shared.exception.GoogleIndisponivelException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Único ponto de chamada à API do Google Calendar (v3), sempre com o access token do usuário. Só envia
 * título e data (evento de dia inteiro, sem descrição). O id do evento é o UUID da tarefa sem hífens,
 * então repetir a criação dá 409 em vez de duplicar. Erros (design D10): 401 vira
 * {@link GoogleAcessoRevogadoException}; 404 numa operação sobre o calendário (ou ao criar evento) vira
 * {@link GoogleCalendarNaoEncontradoException}; 429, 5xx, 403, rede e resposta malformada viram
 * {@link GoogleIndisponivelException}.
 */
@Component
public class GoogleCalendarClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleCalendarClient.class);
    static final String TITULO_CALENDARIO = "Controle de Rotina";
    static final String FUSO = "America/Sao_Paulo";
    static final int POR_PAGINA = 250;
    static final int MAX_PAGINAS = 40;
    /** Só horários e situação: título e descrição nunca são pedidos. */
    private static final String CAMPOS_OCUPACAO =
            "items(status,transparency,start,end,attendees(self,responseStatus)),nextPageToken";

    private final String base;
    private final RestClient rest;

    public GoogleCalendarClient(GoogleCalendarProperties properties, RestClient.Builder builder) {
        this.base = properties.calendarApiUrl();
        this.rest = builder.build();
    }

    /** Id do evento no Google: 32 hexadecimais, dentro do alfabeto aceito ({@code a-v}, {@code 0-9}). */
    public static String idDoEvento(UUID tarefaId) {
        return tarefaId.toString().replace("-", "");
    }

    /** Cria o calendário dedicado "Controle de Rotina" e devolve o id. */
    public String criarCalendario(String accessToken) {
        Resposta<RespostaCalendario> r = enviar(HttpMethod.POST, base + "/calendars", accessToken,
                Map.of("summary", TITULO_CALENDARIO, "timeZone", FUSO), RespostaCalendario.class);
        exigirSucesso(r.status);
        if (r.corpo == null || r.corpo.id() == null || r.corpo.id().isBlank()) {
            log.warn("Google devolveu calendário sem id");
            throw new GoogleIndisponivelException();
        }
        return r.corpo.id();
    }

    /** {@code false} se o calendário não existe (404/410). */
    public boolean calendarioExiste(String accessToken, String calendarId) {
        Resposta<Void> r = enviar(HttpMethod.GET, base + "/calendars/{id}", accessToken, null, Void.class, calendarId);
        if (r.status == 404 || r.status == 410) {
            return false;
        }
        exigirSucesso(r.status);
        return true;
    }

    /** Apaga o calendário; 404/410 conta como apagado ({@code false} = já não existia). */
    public boolean apagarCalendario(String accessToken, String calendarId) {
        Resposta<Void> r = enviar(HttpMethod.DELETE, base + "/calendars/{id}", accessToken, null, Void.class, calendarId);
        if (r.status == 404 || r.status == 410) {
            return false;
        }
        exigirSucesso(r.status);
        return true;
    }

    /** {@code true} se criou; {@code false} se já existia (409, id determinístico) e o chamador deve atualizar. */
    public boolean criarEvento(String accessToken, String calendarId, UUID tarefaId, LocalDate dia, String titulo) {
        Map<String, Object> corpo = corpoDoEvento(tarefaId, dia, titulo);
        corpo.put("id", idDoEvento(tarefaId));
        Resposta<Void> r = enviar(HttpMethod.POST, base + "/calendars/{id}/events", accessToken, corpo, Void.class,
                calendarId);
        if (r.status == 409) {
            return false;
        }
        exigirSucesso(r.status);
        return true;
    }

    /** PUT com {@code status: confirmed} (ressuscita evento cancelado). {@code false} se o evento sumiu (404/410). */
    public boolean atualizarEvento(String accessToken, String calendarId, UUID tarefaId, LocalDate dia, String titulo) {
        Map<String, Object> corpo = corpoDoEvento(tarefaId, dia, titulo);
        corpo.put("status", "confirmed");
        Resposta<Void> r = enviar(HttpMethod.PUT, base + "/calendars/{id}/events/{evento}", accessToken, corpo,
                Void.class, calendarId, idDoEvento(tarefaId));
        if (r.status == 404 || r.status == 410) {
            return false;
        }
        exigirSucesso(r.status);
        return true;
    }

    /** Apaga o evento; 404/410 conta como apagado ({@code false} = já não existia). */
    public boolean apagarEvento(String accessToken, String calendarId, UUID tarefaId) {
        Resposta<Void> r = enviar(HttpMethod.DELETE, base + "/calendars/{id}/events/{evento}", accessToken, null,
                Void.class, calendarId, idDoEvento(tarefaId));
        if (r.status == 404 || r.status == 410) {
            return false;
        }
        exigirSucesso(r.status);
        return true;
    }

    /**
     * Eventos do calendário que o app criou (com a propriedade privada {@code tarefaId}), percorrendo as
     * páginas. Eventos criados à mão e eventos cancelados ficam de fora.
     */
    public List<EventoGoogle> listarEventos(String accessToken, String calendarId) {
        List<EventoGoogle> eventos = new ArrayList<>();
        String pagina = null;
        for (int i = 0; i < MAX_PAGINAS; i++) {
            Resposta<PaginaEventos> r = pagina == null
                    ? enviar(HttpMethod.GET, base + "/calendars/{id}/events?maxResults={max}&singleEvents=true",
                            accessToken, null, PaginaEventos.class, calendarId, POR_PAGINA)
                    : enviar(HttpMethod.GET, base + "/calendars/{id}/events?maxResults={max}&singleEvents=true&pageToken={p}",
                            accessToken, null, PaginaEventos.class, calendarId, POR_PAGINA, pagina);
            exigirSucesso(r.status);
            if (r.corpo == null) {
                log.warn("Google devolveu a lista de eventos sem corpo");
                throw new GoogleIndisponivelException();
            }
            if (r.corpo.items() != null) {
                for (RespostaEvento item : r.corpo.items()) {
                    EventoGoogle evento = converter(item);
                    if (evento != null) {
                        eventos.add(evento);
                    }
                }
            }
            pagina = r.corpo.nextPageToken();
            if (pagina == null || pagina.isBlank()) {
                return eventos;
            }
        }
        log.warn("Calendário com mais de {} páginas de eventos; lista truncada", MAX_PAGINAS);
        return eventos;
    }

    /**
     * Compromissos com hora marcada da agenda principal no período. Dia inteiro, "livre", cancelado, recusado
     * e local de trabalho ficam de fora. Qualquer erro que não seja 401 (inclusive 404 e lista truncada) vira
     * {@link GoogleIndisponivelException}, para nunca recriar o calendário dedicado nem gravar ocupação parcial.
     */
    public List<CompromissoGoogle> listarCompromissos(String accessToken, Instant de, Instant ate) {
        String url = base + "/calendars/primary/events?singleEvents=true&eventTypes=default&eventTypes=focusTime"
                + "&eventTypes=outOfOffice&eventTypes=fromGmail&maxResults={max}&timeMin={de}&timeMax={ate}&fields={campos}";
        List<CompromissoGoogle> compromissos = new ArrayList<>();
        String pagina = null;
        for (int i = 0; i < MAX_PAGINAS; i++) {
            Resposta<PaginaCompromissos> r = pagina == null
                    ? enviar(HttpMethod.GET, url, accessToken, null, PaginaCompromissos.class,
                            POR_PAGINA, de.toString(), ate.toString(), CAMPOS_OCUPACAO)
                    : enviar(HttpMethod.GET, url + "&pageToken={p}", accessToken, null, PaginaCompromissos.class,
                            POR_PAGINA, de.toString(), ate.toString(), CAMPOS_OCUPACAO, pagina);
            if (r.status == 404) {
                log.warn("Google não encontrou a agenda principal");
                throw new GoogleIndisponivelException();
            }
            exigirSucesso(r.status);
            if (r.corpo == null) {
                log.warn("Google devolveu a agenda sem corpo");
                throw new GoogleIndisponivelException();
            }
            if (r.corpo.items() != null) {
                r.corpo.items().stream()
                        .filter(GoogleCalendarClient::ocupaTempo)
                        .forEach(e -> compromissos.add(new CompromissoGoogle(
                                e.start().dateTime().toInstant(), e.end().dateTime().toInstant())));
            }
            pagina = r.corpo.nextPageToken();
            if (pagina == null || pagina.isBlank()) {
                return compromissos;
            }
        }
        log.warn("Agenda principal com mais de {} páginas; leitura descartada", MAX_PAGINAS);
        throw new GoogleIndisponivelException();
    }

    private static boolean ocupaTempo(@Nullable RespostaCompromisso e) {
        return e != null && !"cancelled".equals(e.status()) && !"transparent".equals(e.transparency())
                && e.start() != null && e.start().dateTime() != null
                && e.end() != null && e.end().dateTime() != null
                && (e.attendees() == null || e.attendees().stream()
                        .noneMatch(a -> Boolean.TRUE.equals(a.self()) && "declined".equals(a.responseStatus())));
    }

    private static @Nullable EventoGoogle converter(@Nullable RespostaEvento item) {
        if (item == null || "cancelled".equals(item.status()) || item.extendedProperties() == null
                || item.extendedProperties().privado() == null) {
            return null;
        }
        String bruto = item.extendedProperties().privado().get("tarefaId");
        if (bruto == null) {
            return null;
        }
        try {
            LocalDate dia = item.start() == null || item.start().date() == null
                    ? null : LocalDate.parse(item.start().date());
            return new EventoGoogle(UUID.fromString(bruto), dia, item.summary());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Map<String, Object> corpoDoEvento(UUID tarefaId, LocalDate dia, String titulo) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("summary", titulo);
        corpo.put("start", Map.of("date", dia.toString()));
        corpo.put("end", Map.of("date", dia.plusDays(1).toString()));
        corpo.put("extendedProperties", Map.of("private", Map.of("tarefaId", tarefaId.toString())));
        return corpo;
    }

    private <T> Resposta<T> enviar(HttpMethod metodo, String url, String accessToken, @Nullable Object corpo,
            Class<T> tipo, Object... variaveis) {
        return chamar(() -> {
            RestClient.RequestBodySpec spec = rest.method(metodo)
                    .uri(url, variaveis)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .accept(MediaType.APPLICATION_JSON);
            if (corpo != null) {
                spec = spec.contentType(MediaType.APPLICATION_JSON).body(corpo);
            }
            return spec.exchange((request, response) -> {
                int status = response.getStatusCode().value();
                boolean ok = status >= 200 && status < 300;
                return new Resposta<>(status, ok && tipo != Void.class ? response.bodyTo(tipo) : null);
            });
        });
    }

    private static void exigirSucesso(int status) {
        if (status >= 200 && status < 300) {
            return;
        }
        if (status == 401) {
            throw new GoogleAcessoRevogadoException();
        }
        if (status == 404) {
            throw new GoogleCalendarNaoEncontradoException();
        }
        if (status == 403) {
            log.warn("Google Calendar recusou a chamada (403): cota excedida ou API não habilitada no projeto");
        } else {
            log.warn("Google Calendar respondeu status {}", status);
        }
        throw new GoogleIndisponivelException();
    }

    private static <T> T chamar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (ErrorResponseException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Falha ao chamar o Google Calendar: {}", e.getClass().getSimpleName());
            throw new GoogleIndisponivelException();
        }
    }

    private record Resposta<T>(int status, @Nullable T corpo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaCalendario(@Nullable String id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PaginaEventos(@Nullable List<RespostaEvento> items, @Nullable String nextPageToken) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaEvento(
            @Nullable String status,
            @Nullable String summary,
            @Nullable Data start,
            @Nullable Propriedades extendedProperties
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PaginaCompromissos(@Nullable List<RespostaCompromisso> items, @Nullable String nextPageToken) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaCompromisso(
            @Nullable String status,
            @Nullable String transparency,
            @Nullable Momento start,
            @Nullable Momento end,
            @Nullable List<Participante> attendees
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Momento(@Nullable OffsetDateTime dateTime) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Participante(@Nullable Boolean self, @Nullable String responseStatus) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(@Nullable String date) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Propriedades(@JsonProperty("private") @Nullable Map<String, String> privado) {
    }
}
