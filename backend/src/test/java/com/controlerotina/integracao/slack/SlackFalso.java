package com.controlerotina.integracao.slack;

import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import com.jayway.jsonpath.JsonPath;

/** Slack simulado: grava cada chamada e responde pelo que o teste programar. */
public final class SlackFalso {

    public record Chamada(String url, String autorizacao, String corpo) {
        public String canal() {
            return JsonPath.read(corpo, "$.channel");
        }

        public String texto() {
            return JsonPath.read(corpo, "$.text");
        }
    }

    public final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    public final List<Chamada> chamadas = new CopyOnWriteArrayList<>();
    public volatile Function<Chamada, ResponseCreator> resposta;

    public SlackFalso() {
        reset();
    }

    public void reset() {
        servidor.reset();
        chamadas.clear();
        resposta = chamada -> chamada.url().endsWith("/oauth.v2.access") ? acesso("xoxb-token-secreto", "U11111111")
                : enviado("D99999999");
        servidor.expect(ExpectedCount.manyTimes(), request -> { }).andRespond(request -> {
            Chamada chamada = new Chamada(request.getURI().toString(),
                    request.getHeaders().getFirst("Authorization"),
                    ((MockClientHttpRequest) request).getBodyAsString());
            chamadas.add(chamada);
            return resposta.apply(chamada).createResponse(request);
        });
    }

    public List<Chamada> mensagens() {
        return chamadas.stream().filter(c -> c.url().endsWith("/chat.postMessage")).toList();
    }

    public static ResponseCreator json(String corpo) {
        return withSuccess(corpo, MediaType.APPLICATION_JSON);
    }

    public static ResponseCreator acesso(String token, String usuarioSlack) {
        return json("""
                {"ok":true,"access_token":"%s","team":{"id":"T12345678"},"authed_user":{"id":"%s"}}
                """.formatted(token, usuarioSlack));
    }

    public static ResponseCreator enviado(String canalId) {
        return json("{\"ok\":true,\"channel\":\"" + canalId + "\"}");
    }

    public static ResponseCreator erro(String codigo) {
        return json("{\"ok\":false,\"error\":\"" + codigo + "\"}");
    }

    public static ResponseCreator status(HttpStatus status) {
        return withStatus(status);
    }
}
