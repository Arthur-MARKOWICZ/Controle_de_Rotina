package com.controlerotina.integracao.slack;

import java.util.Base64;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code app.slack}: os quatro primeiros são tudo ou nada; vazios, a integração fica indisponível. */
@ConfigurationProperties("app.slack")
public record SlackProperties(
        @Nullable String clientId,
        @Nullable String clientSecret,
        @Nullable String redirectUri,
        @Nullable String tokenEncryptionKey,
        String authorizeUrl,
        String apiUrl
) {

    public static final int TAMANHO_CHAVE_BYTES = 32;

    public SlackProperties {
        authorizeUrl = preenchido(authorizeUrl) ? authorizeUrl.trim() : "https://slack.com/oauth/v2/authorize";
        apiUrl = preenchido(apiUrl) ? apiUrl.trim() : "https://slack.com/api";
        int preenchidos = (preenchido(clientId) ? 1 : 0) + (preenchido(clientSecret) ? 1 : 0)
                + (preenchido(redirectUri) ? 1 : 0) + (preenchido(tokenEncryptionKey) ? 1 : 0);
        if (preenchidos > 0 && preenchidos < 4) {
            throw new IllegalStateException("Configuração do Slack incompleta: defina juntos APP_SLACK_CLIENT_ID, "
                    + "APP_SLACK_CLIENT_SECRET, APP_SLACK_REDIRECT_URI e APP_SLACK_TOKEN_ENCRYPTION_KEY, "
                    + "ou nenhum deles.");
        }
        if (preenchidos == 4) {
            validarChave(tokenEncryptionKey);
        }
    }

    public boolean disponivel() {
        return preenchido(clientId) && preenchido(clientSecret) && preenchido(redirectUri)
                && preenchido(tokenEncryptionKey);
    }

    @Override
    public String toString() {
        return "SlackProperties[clientId=" + clientId + ", clientSecret=***, redirectUri=" + redirectUri
                + ", tokenEncryptionKey=***, authorizeUrl=" + authorizeUrl + ", apiUrl=" + apiUrl + "]";
    }

    private static void validarChave(String chave) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(chave.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("APP_SLACK_TOKEN_ENCRYPTION_KEY não é base64 válido "
                    + "(gere com: openssl rand -base64 32).");
        }
        if (bytes.length != TAMANHO_CHAVE_BYTES) {
            throw new IllegalStateException("APP_SLACK_TOKEN_ENCRYPTION_KEY deve ter " + TAMANHO_CHAVE_BYTES
                    + " bytes em base64 (gere com: openssl rand -base64 32).");
        }
    }

    private static boolean preenchido(@Nullable String valor) {
        return valor != null && !valor.isBlank();
    }
}
