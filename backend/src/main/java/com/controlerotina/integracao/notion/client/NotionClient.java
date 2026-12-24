package com.controlerotina.integracao.notion.client;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.controlerotina.integracao.notion.NotionProperties;
import com.controlerotina.shared.exception.NotionBaseNaoEncontradaException;
import com.controlerotina.shared.exception.NotionIndisponivelException;
import com.controlerotina.shared.exception.NotionOcupadoException;
import com.controlerotina.shared.exception.NotionSemPermissaoException;
import com.controlerotina.shared.exception.NotionTokenInvalidoException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * API do Notion (bases são "data sources"). Logs nunca incluem token nem corpo.
 * Timeouts vêm de {@code spring.http.clients.*}.
 */
@Component
public class NotionClient {

    private static final Logger log = LoggerFactory.getLogger(NotionClient.class);
    private static final String VERSAO = "2026-12-01";
    private static final int POR_PAGINA = 100;
    private static final int MAXIMO_LINHAS = 2000;
    private static final int MAXIMO_PAGINAS_DE_BASES = 10;
    private static final int MAXIMO_REPETICOES = 2;
    private static final int MAXIMA_ESPERA_SEGUNDOS = 5;
    /** Nenhuma chamada começa depois disto: com o read-timeout de 10 s, a leitura fica abaixo dos 60 s do proxy. */
    private static final Duration PRAZO_LEITURA = Duration.ofSeconds(40);
    private static final Pattern UUID_NOTION = Pattern.compile(
            "[0-9a-fA-F]{8}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{12}");

    private final String apiUrl;
    private final RestClient rest;

    private final Clock clock;

    public NotionClient(NotionProperties properties, RestClient.Builder builder, Clock clock) {
        this.clock = clock;
        this.apiUrl = properties.apiUrl();
        this.rest = builder.build();
    }

    public List<Base> listarBases(String token) {
        List<Base> bases = new ArrayList<>();
        String cursor = null;
        Instant limite = prazoDeLeitura();
        for (int i = 0; i < MAXIMO_PAGINAS_DE_BASES; i++) {
            Map<String, Object> corpo = cursor == null
                    ? Map.of("filter", Map.of("property", "object", "value", "data_source"), "page_size", POR_PAGINA)
                    : Map.of("filter", Map.of("property", "object", "value", "data_source"), "page_size", POR_PAGINA,
                            "start_cursor", cursor);
            Busca busca = chamar(token, () -> rest.post()
                    .uri(URI.create(apiUrl + "/search"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(corpo), Busca.class, false, limite);
            exigir(busca.results()).forEach(r -> bases.add(new Base(r.id(), texto(r.title()))));
            cursor = busca.hasMore() ? busca.nextCursor() : null;
            if (cursor == null) {
                break;
            }
        }
        return bases;
    }

    /** Esquema e linhas de uma base dentro de um único prazo. */
    public Leitura ler(String token, String baseId, Function<List<Coluna>, ColunasEscolhidas> escolher) {
        Instant limite = prazoDeLeitura();
        return consultar(token, baseId, escolher.apply(buscarColunas(token, baseId, limite)), limite);
    }

    public List<Coluna> buscarColunas(String token, String baseId) {
        return buscarColunas(token, baseId, prazoDeLeitura());
    }

    private List<Coluna> buscarColunas(String token, String baseId, Instant limite) {
        // Fora do lambda: a recusa do id não pode virar "Notion indisponível".
        URI uri = URI.create(caminhoDaBase(baseId));
        Esquema esquema = chamar(token, () -> rest.get()
                .uri(uri), Esquema.class, true, limite);
        return exigir(esquema.properties()).entrySet().stream()
                .map(e -> new Coluna(e.getValue().id(), e.getKey(), e.getValue().type(), concluidas(e.getValue())))
                .toList();
    }

    /** Lê até {@value #MAXIMO_LINHAS} linhas, pedindo só as colunas escolhidas. */
    public Leitura consultar(String token, String baseId, ColunasEscolhidas colunas) {
        return consultar(token, baseId, colunas, prazoDeLeitura());
    }

    private Leitura consultar(String token, String baseId, ColunasEscolhidas colunas, Instant limite) {
        String filtro = Stream.of(colunas.titulo(), colunas.prazo(), colunas.estimativa(), colunas.conclusao())
                .filter(Objects::nonNull)
                // Os ids vêm do Notion já codificados para URL: decodifica antes para não codificar duas vezes.
                .map(id -> "filter_properties=" + codificar(URLDecoder.decode(id.replace("+", "%2B"),
                        StandardCharsets.UTF_8)))
                .collect(Collectors.joining("&"));
        URI uri = URI.create(caminhoDaBase(baseId) + "/query?" + filtro);

        List<Linha> linhas = new ArrayList<>();
        String cursor = null;
        boolean cortadaPeloNotion = false;
        while (true) {
            Map<String, Object> corpo = cursor == null
                    ? Map.of("page_size", POR_PAGINA)
                    : Map.of("page_size", POR_PAGINA, "start_cursor", cursor);
            Consulta consulta = chamar(token, () -> rest.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(corpo), Consulta.class, false, limite);
            exigir(consulta.results()).forEach(pagina -> linhas.add(linha(pagina, colunas)));
            cursor = consulta.hasMore() ? consulta.nextCursor() : null;
            // Resultado cortado em 10.000: todas as páginas vêm marcadas, e o cursor segue valendo até lá.
            cortadaPeloNotion |= consulta.requestStatus() != null
                    && "incomplete".equals(consulta.requestStatus().type());
            if (cursor == null || linhas.size() >= MAXIMO_LINHAS) {
                boolean parcial = cortadaPeloNotion || cursor != null || linhas.size() > MAXIMO_LINHAS;
                return new Leitura(List.copyOf(linhas.subList(0, Math.min(linhas.size(), MAXIMO_LINHAS))), parcial);
            }
        }
    }

    private String caminhoDaBase(String baseId) {
        if (!UUID_NOTION.matcher(baseId).matches()) {
            throw new NotionBaseNaoEncontradaException();
        }
        return apiUrl + "/data_sources/" + baseId;
    }

    private static Linha linha(Pagina pagina, ColunasEscolhidas colunas) {
        String titulo = "";
        String prazo = null;
        BigDecimal estimativa = null;
        boolean concluida = false;
        for (Valor valor : exigir(pagina.properties()).values()) {
            if (valor.id().equals(colunas.titulo())) {
                titulo = texto(valor.title());
            } else if (valor.id().equals(colunas.prazo()) && valor.date() != null) {
                prazo = valor.date().end() != null ? valor.date().end() : valor.date().start();
            } else if (valor.id().equals(colunas.estimativa())) {
                estimativa = valor.number();
            } else if (valor.id().equals(colunas.conclusao())) {
                concluida = Boolean.TRUE.equals(valor.checkbox())
                        || (valor.status() != null && colunas.opcoesConcluidas().contains(valor.status().id()));
            }
        }
        return new Linha(pagina.id(), titulo, prazo, estimativa, concluida);
    }

    /** Opções do grupo {@code Complete} de uma coluna de status. */
    private static Set<String> concluidas(Propriedade propriedade) {
        if (propriedade.status() == null || propriedade.status().groups() == null) {
            return Set.of();
        }
        return propriedade.status().groups().stream()
                .filter(g -> "Complete".equals(g.name()) && g.optionIds() != null)
                .flatMap(g -> g.optionIds().stream())
                .collect(Collectors.toSet());
    }

    /** Repete um 429 curto; o resto vira a exceção do status. */
    private <T> T chamar(String token, Supplier<RestClient.RequestHeadersSpec<?>> requisicao, Class<T> tipo,
            boolean esquema, Instant limite) {
        for (int tentativa = 0; ; tentativa++) {
            if (clock.instant().isAfter(limite)) {
                log.warn("Leitura do Notion passou de {} s", PRAZO_LEITURA.toSeconds());
                throw new NotionIndisponivelException();
            }
            Retorno<T> retorno;
            try {
                retorno = requisicao.get()
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Notion-Version", VERSAO)
                        .accept(MediaType.APPLICATION_JSON)
                        .exchange((request, response) -> {
                            int status = response.getStatusCode().value();
                            return new Retorno<>(status, status == 200 ? response.bodyTo(tipo) : null,
                                    response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
                        });
            } catch (RuntimeException e) {
                log.warn("Falha ao chamar o Notion: {} (causa: {})", e.getClass().getSimpleName(), causaRaiz(e));
                throw new NotionIndisponivelException();
            }
            switch (retorno.status()) {
                case 200 -> {
                    return exigir(retorno.corpo());
                }
                case 401 -> throw new NotionTokenInvalidoException();
                case 403 -> throw new NotionSemPermissaoException();
                case 404 -> throw new NotionBaseNaoEncontradaException();
                case 429 -> aguardar(retorno.retryAfter(), tentativa, limite);
                default -> {
                    // Id de base que não é um id responde 400 na leitura do esquema.
                    if (esquema && retorno.status() == 400) {
                        throw new NotionBaseNaoEncontradaException();
                    }
                    log.warn("Notion respondeu status {}", retorno.status());
                    throw new NotionIndisponivelException();
                }
            }
        }
    }

    /** Só erros de I/O levam a mensagem: as demais podem citar o cabeçalho ou o corpo. */
    private static String causaRaiz(Throwable e) {
        while (e.getCause() != null && e.getCause() != e) {
            e = e.getCause();
        }
        return e instanceof IOException ? e.getClass().getSimpleName() + ": " + e.getMessage()
                : e.getClass().getSimpleName();
    }

    private Instant prazoDeLeitura() {
        return clock.instant().plus(PRAZO_LEITURA);
    }

    private void aguardar(@Nullable String retryAfter, int tentativa, Instant limite) {
        int segundos;
        try {
            segundos = retryAfter == null ? 1 : Integer.parseInt(retryAfter.trim());
        } catch (NumberFormatException e) {
            throw new NotionOcupadoException();
        }
        if (tentativa >= MAXIMO_REPETICOES || segundos > MAXIMA_ESPERA_SEGUNDOS
                || clock.instant().plusSeconds(segundos).isAfter(limite)) {
            throw new NotionOcupadoException();
        }
        try {
            Thread.sleep(Math.max(segundos, 0) * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NotionOcupadoException();
        }
    }

    private static <T> T exigir(@Nullable T valor) {
        if (valor == null) {
            throw new NotionIndisponivelException();
        }
        return valor;
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String texto(@Nullable List<Texto> trechos) {
        return trechos == null ? ""
                : trechos.stream().map(Texto::plainText).filter(Objects::nonNull).collect(Collectors.joining());
    }

    public record Base(String id, String nome) {
    }

    public record Coluna(String id, String nome, String tipo, Set<String> opcoesConcluidas) {
    }

    /** Ids das colunas a ler; só o título é obrigatório. */
    public record ColunasEscolhidas(String titulo, @Nullable String prazo, @Nullable String estimativa,
            @Nullable String conclusao, Set<String> opcoesConcluidas) {
    }

    public record Linha(String pageId, String titulo, @Nullable String prazo, @Nullable BigDecimal estimativa,
            boolean concluida) {
    }

    public record Leitura(List<Linha> linhas, boolean parcial) {
    }

    private record Retorno<T>(int status, @Nullable T corpo, @Nullable String retryAfter) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Busca(List<Fonte> results, @JsonProperty("has_more") boolean hasMore,
            @JsonProperty("next_cursor") @Nullable String nextCursor) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Fonte(String id, @Nullable List<Texto> title) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Texto(@JsonProperty("plain_text") @Nullable String plainText) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Esquema(Map<String, Propriedade> properties) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Propriedade(String id, String type, @Nullable Grupos status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Grupos(@Nullable List<Grupo> groups) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Grupo(String name, @JsonProperty("option_ids") @Nullable List<String> optionIds) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Consulta(List<Pagina> results, @JsonProperty("has_more") boolean hasMore,
            @JsonProperty("next_cursor") @Nullable String nextCursor,
            @JsonProperty("request_status") @Nullable Situacao requestStatus) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Situacao(@Nullable String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Pagina(String id, Map<String, Valor> properties) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Valor(String id, @Nullable List<Texto> title, @Nullable Data date, @Nullable BigDecimal number,
            @Nullable Opcao status, @Nullable Boolean checkbox) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(@Nullable String start, @Nullable String end) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Opcao(String id) {
    }
}
