package com.controlerotina.integracao;

/** Falha ao cifrar ou decifrar um token. A mensagem nunca traz o conteúdo do token. */
public class TokenCifraException extends RuntimeException {

    public TokenCifraException(String mensagem) {
        super(mensagem);
    }
}
