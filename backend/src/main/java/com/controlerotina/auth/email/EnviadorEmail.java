package com.controlerotina.auth.email;

/** Envio de e-mail transacional. Implementações nunca propagam falha de envio. */
public interface EnviadorEmail {

    void enviarRedefinicaoSenha(String para, String nome, String link);
}
