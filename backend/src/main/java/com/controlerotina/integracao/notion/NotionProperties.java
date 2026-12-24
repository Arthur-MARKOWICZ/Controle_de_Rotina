package com.controlerotina.integracao.notion;

import java.util.Base64;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code app.notion}: sem a chave de cifra, a integração fica indisponível. */
@ConfigurationProperties("app.notion")
public record NotionProperties(@Nullable String tokenEncryptionKey, String apiUrl) {

    public static final int TAMANHO_CHAVE_BYTES = 32;

    public NotionProperties {
        apiUrl = preenchido(apiUrl) ? apiUrl.trim() : "https://api.notion.com/v1";
        if (preenchido(tokenEncryptionKey)) {
            validarChave(tokenEncryptionKey);
        }
    }

    public boolean disponivel() {
        return preenchido(tokenEncryptionKey);
    }

    @Override
    public String toString() {
        return "NotionProperties[tokenEncryptionKey=***, apiUrl=" + apiUrl + "]";
    }

    private static void validarChave(String chave) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(chave.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("APP_NOTION_TOKEN_ENCRYPTION_KEY não é base64 válido "
                    + "(gere com: openssl rand -base64 32).");
        }
        if (bytes.length != TAMANHO_CHAVE_BYTES) {
            throw new IllegalStateException("APP_NOTION_TOKEN_ENCRYPTION_KEY deve ter " + TAMANHO_CHAVE_BYTES
                    + " bytes em base64 (gere com: openssl rand -base64 32).");
        }
    }

    private static boolean preenchido(@Nullable String valor) {
        return valor != null && !valor.isBlank();
    }
}
