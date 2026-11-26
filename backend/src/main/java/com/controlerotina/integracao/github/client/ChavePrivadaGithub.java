package com.controlerotina.integracao.github.client;

import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/**
 * Lê a chave privada do GitHub App em PEM PKCS#8 ({@code BEGIN PRIVATE KEY}). Aceita {@code \n}
 * literal, porque variável de ambiente costuma vir numa linha só. Qualquer outro formato é erro de
 * configuração e derruba a partida.
 */
public final class ChavePrivadaGithub {

    static final String CABECALHO_PKCS8 = "-----BEGIN PRIVATE KEY-----";
    static final String RODAPE_PKCS8 = "-----END PRIVATE KEY-----";
    static final String CABECALHO_PKCS1 = "-----BEGIN RSA PRIVATE KEY-----";
    static final String COMO_CONVERTER =
            "Converta a chave do GitHub App com: openssl pkcs8 -topk8 -nocrypt -in app.pem -out app-pkcs8.pem";

    private ChavePrivadaGithub() {
    }

    public static RSAPrivateKey ler(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new IllegalStateException("APP_GITHUB_PRIVATE_KEY vazia.");
        }
        String texto = pem.replace("\\n", "\n").strip();
        if (texto.startsWith(CABECALHO_PKCS1)) {
            throw new IllegalStateException(
                    "APP_GITHUB_PRIVATE_KEY está em PKCS#1 (BEGIN RSA PRIVATE KEY). " + COMO_CONVERTER);
        }
        if (!texto.startsWith(CABECALHO_PKCS8) || !texto.endsWith(RODAPE_PKCS8)) {
            throw new IllegalStateException(
                    "APP_GITHUB_PRIVATE_KEY não é um PEM PKCS#8 (BEGIN PRIVATE KEY). " + COMO_CONVERTER);
        }
        String base64 = texto
                .substring(CABECALHO_PKCS8.length(), texto.length() - RODAPE_PKCS8.length())
                .replaceAll("\\s", "");
        try {
            byte[] der = Base64.getDecoder().decode(base64);
            return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException(
                    "APP_GITHUB_PRIVATE_KEY inválida: não é uma chave RSA PKCS#8. " + COMO_CONVERTER, e);
        }
    }
}
