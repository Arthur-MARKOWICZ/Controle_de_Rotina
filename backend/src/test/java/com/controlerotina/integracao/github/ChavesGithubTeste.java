package com.controlerotina.integracao.github;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

/** Par RSA gerado em memória para os testes: nenhuma chave versionada. */
public final class ChavesGithubTeste {

    public static final KeyPair PAR = gerar("RSA", 2048);

    private ChavesGithubTeste() {
    }

    public static String pemPkcs8() {
        return pem(PAR);
    }

    public static RSAPublicKey publica() {
        return (RSAPublicKey) PAR.getPublic();
    }

    public static String pem(KeyPair par) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(par.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + base64 + "\n-----END PRIVATE KEY-----\n";
    }

    public static KeyPair gerar(String algoritmo, int tamanho) {
        try {
            KeyPairGenerator gerador = KeyPairGenerator.getInstance(algoritmo);
            gerador.initialize(tamanho);
            return gerador.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
