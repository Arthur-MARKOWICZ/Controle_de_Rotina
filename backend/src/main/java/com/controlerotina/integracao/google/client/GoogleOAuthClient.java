package com.controlerotina.integracao.google.client;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.shared.exception.CodigoAutorizacaoInvalidoException;
import com.controlerotina.shared.exception.GoogleAcessoRevogadoException;
import com.controlerotina.shared.exception.GoogleIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGoogleIndisponivelException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * OAuth2 do Google (fluxo de código no servidor): URL de consentimento, troca do {@code code},
 * renovação do access token e revogação. Rede, timeout, 5xx e resposta malformada viram
 * {@link GoogleIndisponivelException}. Mensagens e logs nunca incluem token, {@code client_secret} nem o corpo
 * bruto da resposta. Timeouts vêm de {@code spring.http.clients.*}.
 */
@Component
public class GoogleOAuthClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleOAuthClient.class);
    public static final String ESCOPO = "https://www.googleapis.com/auth/calendar.app.created";
    public static final String ESCOPO_AGENDA = "https://www.googleapis.com/auth/calendar.events.owned.readonly";

    private final GoogleCalendarProperties properties;
    private final RestClient rest;

    public GoogleOAuthClient(GoogleCalendarProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.rest = builder.build();
    }

    public boolean disponivel() {
        return properties.disponivel();
    }

    /** URL de consentimento; {@code prompt=consent} força o Google a devolver refresh token. */
    public String urlConsentimento(String state, boolean lerAgenda) {
        exigirDisponivel();
        return UriComponentsBuilder.fromUriString(properties.oauthUrl())
                .queryParam("client_id", properties.clientId())
                .queryParam("redirect_uri", properties.redirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", lerAgenda ? ESCOPO + " " + ESCOPO_AGENDA : ESCOPO)
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", state)
                .encode()
                .build()
                .toUriString();
    }

    /**
     * Troca o {@code code} por tokens. {@code invalid_grant} (code usado ou inválido) e resposta sem
     * refresh token viram {@link CodigoAutorizacaoInvalidoException}.
     */
    public TokensGoogle trocarCodigo(String code) {
        MultiValueMap<String, String> form = formBase();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", properties.redirectUri());
        Resposta resposta = postarToken(form);
        if (resposta.status == 400 && "invalid_grant".equals(resposta.erro())) {
            throw new CodigoAutorizacaoInvalidoException();
        }
        exigirSucesso(resposta.status);
        RespostaToken corpo = resposta.corpo;
        if (corpo == null || vazio(corpo.accessToken())) {
            log.warn("Google devolveu a troca de código sem access_token");
            throw new GoogleIndisponivelException();
        }
        if (vazio(corpo.refreshToken())) {
            log.warn("Google devolveu a troca de código sem refresh_token");
            throw new CodigoAutorizacaoInvalidoException();
        }
        return new TokensGoogle(corpo.refreshToken(), corpo.accessToken(), corpo.scope());
    }

    /** Pede um access token novo (1 h, nunca guardado). {@code invalid_grant} ou 401 viram acesso revogado. */
    public String renovarAccessToken(String refreshToken) {
        MultiValueMap<String, String> form = formBase();
        form.add("grant_type", "refresh_token");
        form.add("refresh_token", refreshToken);
        Resposta resposta = postarToken(form);
        if (resposta.status == 401 || (resposta.status == 400 && "invalid_grant".equals(resposta.erro()))) {
            throw new GoogleAcessoRevogadoException();
        }
        exigirSucesso(resposta.status);
        if (resposta.corpo == null || vazio(resposta.corpo.accessToken())) {
            log.warn("Google devolveu a renovação sem access_token");
            throw new GoogleIndisponivelException();
        }
        return resposta.corpo.accessToken();
    }

    /** Revoga o token no Google. 400 (já revogado ou inválido) é tolerado. */
    public void revogar(String token) {
        exigirDisponivel();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("token", token);
        int status = chamar(() -> rest.post()
                .uri(properties.revokeUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .exchange((request, response) -> response.getStatusCode().value()));
        if (status != 400) {
            exigirSucesso(status);
        }
    }

    private Resposta postarToken(MultiValueMap<String, String> form) {
        exigirDisponivel();
        return chamar(() -> rest.post()
                .uri(properties.tokenUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON)
                .body(form)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status >= 200 && status < 300) {
                        return new Resposta(status, response.bodyTo(RespostaToken.class), null);
                    }
                    return new Resposta(status, null, lerErro(response));
                }));
    }

    private static @Nullable String lerErro(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response) {
        try {
            RespostaErro erro = response.bodyTo(RespostaErro.class);
            return erro == null ? null : erro.error();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private MultiValueMap<String, String> formBase() {
        exigirDisponivel();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        return form;
    }

    private void exigirDisponivel() {
        if (!properties.disponivel()) {
            throw new IntegracaoGoogleIndisponivelException();
        }
    }

    private static void exigirSucesso(int status) {
        if (status >= 200 && status < 300) {
            return;
        }
        if (status == 400 || status == 401 || status == 403) {
            log.warn("Google recusou a chamada OAuth (status {}): confira APP_GOOGLE_CLIENT_ID, "
                    + "APP_GOOGLE_CLIENT_SECRET e APP_GOOGLE_REDIRECT_URI", status);
        } else {
            log.warn("Google respondeu status {} no OAuth", status);
        }
        throw new GoogleIndisponivelException();
    }

    private static <T> T chamar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (ErrorResponseException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Falha ao chamar o Google (OAuth): {}", e.getClass().getSimpleName());
            throw new GoogleIndisponivelException();
        }
    }

    private static boolean vazio(@Nullable String valor) {
        return valor == null || valor.isBlank();
    }

    private record Resposta(int status, @Nullable RespostaToken corpo, @Nullable String erro) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaToken(
            @JsonProperty("access_token") @Nullable String accessToken,
            @JsonProperty("refresh_token") @Nullable String refreshToken,
            @Nullable String scope
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaErro(@Nullable String error) {
    }
}
