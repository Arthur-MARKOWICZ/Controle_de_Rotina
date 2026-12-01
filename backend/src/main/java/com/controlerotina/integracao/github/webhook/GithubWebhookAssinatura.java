package com.controlerotina.integracao.github.webhook;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.jspecify.annotations.Nullable;

/**
 * Verifica {@code X-Hub-Signature-256} (HMAC-SHA256 do corpo bruto) em tempo constante.
 * Secret vazio/ausente ou assinatura ausente/inválida → rejeição.
 */
public final class GithubWebhookAssinatura {

    private static final String PREFIXO = "sha256=";
    private static final String ALGORITMO = "HmacSHA256";

    private GithubWebhookAssinatura() {
    }

    /**
     * @return {@code true} se a assinatura for válida para o corpo e o secret
     */
    public static boolean valida(byte[] corpo, @Nullable String assinaturaHeader, @Nullable String secret) {
        if (secret == null || secret.isBlank()) {
            return false;
        }
        if (assinaturaHeader == null || assinaturaHeader.isBlank()) {
            return false;
        }
        String header = assinaturaHeader.trim();
        if (!header.regionMatches(true, 0, PREFIXO, 0, PREFIXO.length())) {
            return false;
        }
        String hexRecebido = header.substring(PREFIXO.length()).trim();
        if (hexRecebido.isEmpty()) {
            return false;
        }
        byte[] esperado;
        try {
            esperado = hmacSha256(corpo, secret);
        } catch (IllegalStateException ex) {
            return false;
        }
        byte[] recebido;
        try {
            recebido = HexFormat.of().parseHex(hexRecebido.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return false;
        }
        return MessageDigest.isEqual(esperado, recebido);
    }

    /** Gera o valor completo do cabeçalho {@code sha256=<hex>} para testes e clientes. */
    public static String assinar(byte[] corpo, String secret) {
        return PREFIXO + HexFormat.of().formatHex(hmacSha256(corpo, secret));
    }

    private static byte[] hmacSha256(byte[] corpo, String secret) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITMO));
            return mac.doFinal(corpo == null ? new byte[0] : corpo);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("HMAC-SHA256 indisponível", ex);
        }
    }
}
