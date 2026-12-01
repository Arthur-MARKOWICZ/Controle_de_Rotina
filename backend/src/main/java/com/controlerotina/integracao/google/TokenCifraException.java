package com.controlerotina.integracao.google;

/** Falha ao cifrar ou decifrar o refresh token. A mensagem nunca traz o conteúdo do token. */
public class TokenCifraException extends RuntimeException {

    public TokenCifraException(String mensagem) {
        super(mensagem);
    }
}
