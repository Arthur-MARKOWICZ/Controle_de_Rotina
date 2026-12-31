package com.controlerotina.auth.email;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * E-mail transacional (Resend). Sem {@code resendApiKey} o link só é logado (local/CI). Com a chave, {@code from}
 * e {@code appBaseUrl} são obrigatórios. O Resend só entrega a terceiros com domínio verificado (SPF/DKIM).
 */
@ConfigurationProperties(prefix = "app.mail")
public record EmailProperties(
        @Nullable String resendApiKey,
        @Nullable String from,
        @Nullable String appBaseUrl,
        String resendUrl
) {

    public static final String RESEND_URL_PADRAO = "https://api.resend.com/emails";

    public EmailProperties {
        resendUrl = preenchido(resendUrl) ? resendUrl.trim() : RESEND_URL_PADRAO;
        if (preenchido(resendApiKey) && (!preenchido(from) || !preenchido(appBaseUrl))) {
            throw new IllegalStateException(
                    "Com RESEND_API_KEY, defina também MAIL_FROM e APP_BASE_URL.");
        }
    }

    @Override
    public String toString() {
        return "EmailProperties[resendApiKey=***, from=" + from + ", appBaseUrl=" + appBaseUrl + "]";
    }

    public boolean resendAtivo() {
        return preenchido(resendApiKey);
    }

    /** Link da tela web; o token vai no fragmento para não aparecer em log de acesso nem em Referer. */
    public String linkRedefinicao(String token) {
        return base() + "/redefinir-senha#token=" + token;
    }

    public String linkVerificacao(String token) {
        return base() + "/confirmar-email#token=" + token;
    }

    /** Tela onde se desliga o resumo diário. */
    public String linkConta() {
        return base() + "/perfil/conta";
    }

    private String base() {
        String base = preenchido(appBaseUrl) ? appBaseUrl.trim() : "http://localhost:5173";
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static boolean preenchido(@Nullable String valor) {
        return valor != null && !valor.isBlank();
    }
}
