package com.controlerotina.integracao;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.jspecify.annotations.Nullable;

/**
 * AES-256-GCM com IV aleatório por valor; o texto guardado é {@code base64(iv || ciphertext+tag)}.
 * Cada integração cria o seu, com a própria chave; sem chave, cifrar ou decifrar falha.
 */
public class TokenCifrador {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom aleatorio = new SecureRandom();
    private final SecretKeySpec chave;

    public TokenCifrador(@Nullable String chaveBase64) {
        this.chave = chaveBase64 == null || chaveBase64.isBlank()
                ? null
                : new SecretKeySpec(Base64.getDecoder().decode(chaveBase64.trim()), "AES");
    }

    public String cifrar(String texto) {
        exigirChave();
        byte[] iv = new byte[IV_BYTES];
        aleatorio.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, chave, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cifrado = cipher.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            byte[] saida = Arrays.copyOf(iv, IV_BYTES + cifrado.length);
            System.arraycopy(cifrado, 0, saida, IV_BYTES, cifrado.length);
            return Base64.getEncoder().encodeToString(saida);
        } catch (GeneralSecurityException e) {
            throw new TokenCifraException("Falha ao cifrar o token.");
        }
    }

    public String decifrar(String cifrado) {
        exigirChave();
        byte[] entrada;
        try {
            entrada = Base64.getDecoder().decode(cifrado);
        } catch (IllegalArgumentException e) {
            throw new TokenCifraException("Token cifrado inválido.");
        }
        if (entrada.length < IV_BYTES + TAG_BITS / 8) {
            throw new TokenCifraException("Token cifrado inválido.");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, chave, new GCMParameterSpec(TAG_BITS, entrada, 0, IV_BYTES));
            return new String(cipher.doFinal(entrada, IV_BYTES, entrada.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new TokenCifraException("Não foi possível decifrar o token (valor adulterado ou chave diferente).");
        }
    }

    private void exigirChave() {
        if (chave == null) {
            throw new TokenCifraException("Chave de cifra não configurada.");
        }
    }
}
