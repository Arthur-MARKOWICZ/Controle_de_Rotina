package com.controlerotina.integracao.github;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração do GitHub App (variáveis {@code APP_GITHUB_*}). Tudo opcional: sem id, slug e chave
 * a integração fica indisponível e a API sobe normalmente.
 */
@ConfigurationProperties(prefix = "app.github")
public record GithubAppProperties(
        @Nullable String appId,
        @Nullable String slug,
        @Nullable String privateKey,
        @Nullable String webhookSecret,
        @Nullable String apiUrl
) {

    public static final String API_URL_PADRAO = "https://api.github.com";

    public boolean disponivel() {
        return preenchido(appId) && preenchido(slug) && preenchido(privateKey);
    }

    public String apiUrlOuPadrao() {
        return preenchido(apiUrl) ? apiUrl : API_URL_PADRAO;
    }

    private static boolean preenchido(@Nullable String valor) {
        return valor != null && !valor.isBlank();
    }
}
