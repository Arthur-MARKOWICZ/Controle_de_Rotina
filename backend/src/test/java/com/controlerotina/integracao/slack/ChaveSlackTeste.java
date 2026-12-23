package com.controlerotina.integracao.slack;

import java.util.Arrays;
import java.util.Base64;

/** Chave AES-256 de teste e propriedades de teste do Slack. */
public final class ChaveSlackTeste {

    public static final String CHAVE = chave((byte) 11);
    public static final String AUTHORIZE = "https://slack.test/oauth/v2/authorize";
    public static final String API = "https://slack.test/api";

    private ChaveSlackTeste() {
    }

    public static SlackProperties properties() {
        return new SlackProperties("cid-slack", "segredo-slack", "http://localhost/retorno", CHAVE, AUTHORIZE, API);
    }

    private static String chave(byte valor) {
        byte[] b = new byte[32];
        Arrays.fill(b, valor);
        return Base64.getEncoder().encodeToString(b);
    }
}
