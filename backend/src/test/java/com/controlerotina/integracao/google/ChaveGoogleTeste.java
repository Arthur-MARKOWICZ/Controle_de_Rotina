package com.controlerotina.integracao.google;

import java.util.Arrays;
import java.util.Base64;

/** Chave AES-256 de teste (32 bytes em base64) e propriedades de teste. */
public final class ChaveGoogleTeste {

    public static final String CHAVE = Base64.getEncoder().encodeToString(bytes((byte) 7));
    public static final String OUTRA_CHAVE = Base64.getEncoder().encodeToString(bytes((byte) 9));
    public static final String OAUTH = "https://accounts.google.test/auth";
    public static final String TOKEN = "https://oauth2.google.test/token";
    public static final String REVOKE = "https://oauth2.google.test/revoke";
    public static final String API = "https://calendar.google.test/v3";

    private ChaveGoogleTeste() {
    }

    public static GoogleCalendarProperties properties() {
        return new GoogleCalendarProperties("cid-123", "segredo-do-cliente", "http://localhost/retorno", CHAVE,
                OAUTH, TOKEN, REVOKE, API);
    }

    private static byte[] bytes(byte valor) {
        byte[] b = new byte[32];
        Arrays.fill(b, valor);
        return b;
    }
}
