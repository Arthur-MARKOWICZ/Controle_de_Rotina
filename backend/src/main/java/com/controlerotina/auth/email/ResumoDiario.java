package com.controlerotina.auth.email;

import java.time.LocalDate;
import java.util.List;

/** Conteúdo do resumo do dia. {@code atrasadas} vem completa e ordenada; o envio corta a lista. */
public record ResumoDiario(LocalDate data, boolean aguardandoAprovacao, List<Bloco> blocos, List<String> atrasadas) {

    public record Bloco(String titulo, int duracaoMinutos) {
    }
}
