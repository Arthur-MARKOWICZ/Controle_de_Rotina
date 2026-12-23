package com.controlerotina.integracao.slack.client;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import com.controlerotina.integracao.slack.SlackProperties;
import com.controlerotina.shared.exception.IntegracaoSlackIndisponivelException;
import com.controlerotina.shared.exception.SlackAcessoRevogadoException;
import com.controlerotina.shared.exception.SlackCanalRecusadoException;
import com.controlerotina.shared.exception.SlackCodigoInvalidoException;
import com.controlerotina.shared.exception.SlackIndisponivelException;
import com.controlerotina.shared.exception.SlackLimiteException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Web API do Slack. Os erros vêm em {@code ok:false} com status 200, então o corpo é sempre conferido.
 * Logs nunca incluem token, {@code client_secret}, código nem corpo. Timeouts vêm de {@code spring.http.clients.*}.
 */
@Component
public class SlackClient {

    private static final Logger log = LoggerFactory.getLogger(SlackClient.class);
    private static final String ESCOPO = "chat:write";

    private final SlackProperties properties;
    private final RestClient rest;

    public SlackClient(SlackProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.rest = builder.build();
    }

    public boolean disponivel() {
        return properties.disponivel();
    }

    public String urlAutorizacao(String state) {
        exigirDisponivel();
        return UriComponentsBuilder.fromUriString(properties.authorizeUrl())
                .queryParam("client_id", properties.clientId())
                .queryParam("redirect_uri", properties.redirectUri())
                .queryParam("scope", ESCOPO)
                .queryParam("state", state)
                .encode()
                .build()
                .toUriString();
    }

    public AcessoSlack trocarCodigo(String code) {
        exigirDisponivel();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("redirect_uri", properties.redirectUri());
        form.add("code", code);
        Resposta resposta = chamar(rest.post()
                .uri(properties.apiUrl() + "/oauth.v2.access")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form));
        String time = resposta.team() == null ? null : resposta.team().id();
        String usuario = resposta.authedUser() == null ? null : resposta.authedUser().id();
        if (!resposta.ok() || vazio(resposta.accessToken()) || vazio(time) || vazio(usuario)) {
            log.warn("Slack não concluiu a troca do código: {}", resposta.error());
            throw new SlackCodigoInvalidoException();
        }
        return new AcessoSlack(resposta.accessToken(), time, usuario);
    }

    /** @return o ID do canal em que o Slack postou. */
    public String enviarMensagem(String botToken, String canal, String texto) {
        Resposta resposta = chamar(rest.post()
                .uri(properties.apiUrl() + "/chat.postMessage")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + botToken)
                .contentType(new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8))
                .body(Map.of("channel", canal, "text", texto)));
        if (!resposta.ok()) {
            String erro = String.valueOf(resposta.error());
            switch (erro) {
                case "token_revoked", "invalid_auth", "account_inactive" -> throw new SlackAcessoRevogadoException();
                case "not_in_channel", "channel_not_found", "is_archived" -> throw new SlackCanalRecusadoException(erro);
                default -> {
                    log.warn("Slack recusou a mensagem: {}", erro);
                    throw new SlackIndisponivelException();
                }
            }
        }
        if (vazio(resposta.channel())) {
            throw new SlackIndisponivelException();
        }
        return resposta.channel();
    }

    private Resposta chamar(RestClient.RequestHeadersSpec<?> requisicao) {
        Retorno retorno;
        try {
            retorno = requisicao.accept(MediaType.APPLICATION_JSON).exchange((request, response) -> {
                int status = response.getStatusCode().value();
                return new Retorno(status, status == 200 ? response.bodyTo(Resposta.class) : null);
            });
        } catch (RuntimeException e) {
            log.warn("Falha ao chamar o Slack: {}", e.getClass().getSimpleName());
            throw new SlackIndisponivelException();
        }
        Resposta corpo = retorno.corpo();
        if (retorno.status() == 429 || (corpo != null && "ratelimited".equals(corpo.error()))) {
            throw new SlackLimiteException();
        }
        if (corpo == null) {
            log.warn("Slack respondeu status {} sem corpo utilizável", retorno.status());
            throw new SlackIndisponivelException();
        }
        return corpo;
    }

    private void exigirDisponivel() {
        if (!properties.disponivel()) {
            throw new IntegracaoSlackIndisponivelException();
        }
    }

    private static boolean vazio(@Nullable String valor) {
        return valor == null || valor.isBlank();
    }

    private record Retorno(int status, @Nullable Resposta corpo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Resposta(
            boolean ok,
            @Nullable String error,
            @JsonProperty("access_token") @Nullable String accessToken,
            @Nullable Identificado team,
            @JsonProperty("authed_user") @Nullable Identificado authedUser,
            @Nullable String channel
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Identificado(@Nullable String id) {
    }
}
