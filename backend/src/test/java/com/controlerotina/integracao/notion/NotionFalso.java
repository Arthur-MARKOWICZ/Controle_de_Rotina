package com.controlerotina.integracao.notion;

import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import com.jayway.jsonpath.JsonPath;

/**
 * Notion simulado: grava cada chamada e responde pelo que o teste programar. Sem programação, serve a base
 * {@code 11111111-1111-1111-1111-111111111111} com o esquema fixo e pagina {@link #linhas} de 100 em 100.
 */
public final class NotionFalso {

    public static final String API = "https://notion.test/v1";
    public static final String CHAVE = chave((byte) 13);
    public static final String TOKEN = "ntn_token_secreto";

    public record Chamada(String metodo, String url, String autorizacao, String versao, String corpo) {
        public boolean ehBusca() {
            return url.endsWith("/search");
        }

        public boolean ehConsulta() {
            return url.contains("/query");
        }
    }

    public final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    public final List<Chamada> chamadas = new CopyOnWriteArrayList<>();
    public final List<String> linhas = new ArrayList<>();
    public volatile Function<Chamada, ResponseCreator> resposta;

    public NotionFalso() {
        reset();
    }

    public void reset() {
        servidor.reset();
        chamadas.clear();
        linhas.clear();
        resposta = this::padrao;
        servidor.expect(ExpectedCount.manyTimes(), request -> { }).andRespond(request -> {
            Chamada chamada = new Chamada(request.getMethod().name(), request.getURI().toString(),
                    request.getHeaders().getFirst("Authorization"),
                    request.getHeaders().getFirst("Notion-Version"),
                    ((MockClientHttpRequest) request).getBodyAsString());
            chamadas.add(chamada);
            return resposta.apply(chamada).createResponse(request);
        });
    }

    public ResponseCreator padrao(Chamada chamada) {
        if (chamada.ehBusca()) {
            return bases("11111111-1111-1111-1111-111111111111", "Faculdade");
        }
        if (chamada.ehConsulta()) {
            int inicio = chamada.corpo().contains("start_cursor")
                    ? Integer.parseInt(JsonPath.read(chamada.corpo(), "$.start_cursor")) : 0;
            int fim = Math.min(inicio + 100, linhas.size());
            return pagina(linhas.subList(inicio, fim), fim < linhas.size() ? String.valueOf(fim) : null);
        }
        return esquema();
    }

    public static ResponseCreator json(String corpo) {
        return withSuccess(corpo, MediaType.APPLICATION_JSON);
    }

    public static ResponseCreator bases(String id, String nome) {
        return json("""
                {"results":[{"object":"data_source","id":"%s","title":[{"plain_text":"%s"}]}],
                 "has_more":false,"next_cursor":null}
                """.formatted(id, nome));
    }

    /** Título "Nome", datas "Entrega", números "Estimativa", status "Situação" e caixa "Feito". */
    public static ResponseCreator esquema() {
        return json("""
                {"object":"data_source","id":"11111111-1111-1111-1111-111111111111","properties":{
                 "Nome":{"id":"title","name":"Nome","type":"title","title":{}},
                 "Entrega":{"id":"praz","name":"Entrega","type":"date","date":{}},
                 "Estimativa":{"id":"esti","name":"Estimativa","type":"number","number":{}},
                 "Situação":{"id":"situ","name":"Situação","type":"status","status":{
                   "options":[{"id":"o-fazer","name":"A fazer"},{"id":"o-feito","name":"Feito"},
                              {"id":"o-cancelado","name":"Cancelado"}],
                   "groups":[{"name":"To-do","option_ids":["o-fazer"]},
                             {"name":"Complete","option_ids":["o-feito","o-cancelado"]}]}},
                 "Feito":{"id":"chk","name":"Feito","type":"checkbox","checkbox":{}},
                 "Notas":{"id":"nota","name":"Notas","type":"rich_text","rich_text":{}}
                }}
                """);
    }

    /** Linha com título; {@code props} são propriedades extras vindas de {@link #data}, {@link #numero} etc. */
    public static String linha(String id, String titulo, String... props) {
        List<String> todas = new ArrayList<>();
        todas.add("\"Nome\":{\"id\":\"title\",\"type\":\"title\",\"title\":[{\"plain_text\":\"" + titulo + "\"}]}");
        todas.addAll(Arrays.asList(props));
        return "{\"object\":\"page\",\"id\":\"" + id + "\",\"properties\":{" + String.join(",", todas) + "}}";
    }

    public static String data(String inicio, String fim) {
        return "\"Entrega\":{\"id\":\"praz\",\"type\":\"date\",\"date\":" + (inicio == null ? "null"
                : "{\"start\":\"" + inicio + "\",\"end\":" + (fim == null ? "null" : "\"" + fim + "\"") + "}") + "}";
    }

    public static String numero(String valor) {
        return "\"Estimativa\":{\"id\":\"esti\",\"type\":\"number\",\"number\":" + valor + "}";
    }

    public static String status(String opcaoId) {
        return "\"Situação\":{\"id\":\"situ\",\"type\":\"status\",\"status\":"
                + (opcaoId == null ? "null" : "{\"id\":\"" + opcaoId + "\",\"name\":\"x\"}") + "}";
    }

    public static String caixa(boolean marcada) {
        return "\"Feito\":{\"id\":\"chk\",\"type\":\"checkbox\",\"checkbox\":" + marcada + "}";
    }

    public static ResponseCreator pagina(List<String> linhas, String proximo) {
        return json("{\"results\":[" + String.join(",", linhas) + "],\"has_more\":" + (proximo != null)
                + ",\"next_cursor\":" + (proximo == null ? "null" : "\"" + proximo + "\"") + "}");
    }

    public static ResponseCreator falha(HttpStatus status) {
        return withStatus(status);
    }

    public static ResponseCreator limite(String retryAfterSegundos) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Retry-After", retryAfterSegundos);
        return withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(headers);
    }

    private static String chave(byte valor) {
        byte[] b = new byte[32];
        Arrays.fill(b, valor);
        return Base64.getEncoder().encodeToString(b);
    }
}
