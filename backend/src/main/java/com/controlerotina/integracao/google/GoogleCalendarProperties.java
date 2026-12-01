package com.controlerotina.integracao.google;

import java.util.Base64;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração do Google Calendar (variáveis {@code APP_GOOGLE_*}). Vazia por inteiro a integração fica
 * indisponível e a API sobe normalmente; preenchida pela metade, ou com chave de cifra inválida, a
 * partida falha. As mensagens de erro nunca trazem o valor de segredo.
 */
@ConfigurationProperties(prefix = "app.google")
public record GoogleCalendarProperties(
        @Nullable String clientId,
        @Nullable String clientSecret,
        @Nullable String redirectUri,
        @Nullable String tokenEncryptionKey,
        String oauthUrl,
        String tokenUrl,
        String revokeUrl,
        String calendarApiUrl
) {

    public static final String OAUTH_URL_PADRAO = "https://accounts.google.com/o/oauth2/v2/auth";
    public static final String TOKEN_URL_PADRAO = "https://oauth2.googleapis.com/token";
    public static final String REVOKE_URL_PADRAO = "https://oauth2.googleapis.com/revoke";
    public static final String CALENDAR_API_URL_PADRAO = "https://www.googleapis.com/calendar/v3";
    public static final int TAMANHO_CHAVE_BYTES = 32;

    public GoogleCalendarProperties {
        oauthUrl = ouPadrao(oauthUrl, OAUTH_URL_PADRAO);
        tokenUrl = ouPadrao(tokenUrl, TOKEN_URL_PADRAO);
        revokeUrl = ouPadrao(revokeUrl, REVOKE_URL_PADRAO);
        calendarApiUrl = ouPadrao(calendarApiUrl, CALENDAR_API_URL_PADRAO);
        int preenchidos = (preenchido(clientId) ? 1 : 0) + (preenchido(clientSecret) ? 1 : 0)
                + (preenchido(redirectUri) ? 1 : 0) + (preenchido(tokenEncryptionKey) ? 1 : 0);
        if (preenchidos > 0 && preenchidos < 4) {
            throw new IllegalStateException("Configuração do Google Calendar incompleta: defina juntos "
                    + "APP_GOOGLE_CLIENT_ID, APP_GOOGLE_CLIENT_SECRET, APP_GOOGLE_REDIRECT_URI e "
                    + "APP_GOOGLE_TOKEN_ENCRYPTION_KEY, ou nenhum deles.");
        }
        if (preenchidos == 4) {
            validarChave(tokenEncryptionKey);
        }
    }

    @Override
    public String toString() {
        return "GoogleCalendarProperties[clientId=" + clientId + ", clientSecret=***, redirectUri=" + redirectUri
                + ", tokenEncryptionKey=***, oauthUrl=" + oauthUrl + ", tokenUrl=" + tokenUrl
                + ", revokeUrl=" + revokeUrl + ", calendarApiUrl=" + calendarApiUrl + "]";
    }

    public boolean disponivel() {
        return preenchido(clientId) && preenchido(clientSecret) && preenchido(redirectUri)
                && preenchido(tokenEncryptionKey);
    }

    private static void validarChave(String chave) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(chave.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("APP_GOOGLE_TOKEN_ENCRYPTION_KEY não é base64 válido "
                    + "(gere com: openssl rand -base64 32).");
        }
        if (bytes.length != TAMANHO_CHAVE_BYTES) {
            throw new IllegalStateException("APP_GOOGLE_TOKEN_ENCRYPTION_KEY deve ter " + TAMANHO_CHAVE_BYTES
                    + " bytes em base64 (gere com: openssl rand -base64 32).");
        }
    }

    private static String ouPadrao(@Nullable String valor, String padrao) {
        return preenchido(valor) ? valor.trim() : padrao;
    }

    private static boolean preenchido(@Nullable String valor) {
        return valor != null && !valor.isBlank();
    }
}
