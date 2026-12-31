package com.controlerotina.habito.repository;

import java.time.Instant;
import java.util.UUID;

/** O que a meta mostra do hábito fonte do alvo, sem carregar a entidade e suas coleções. */
public record HabitoFonteLinha(UUID id, String titulo, String unidade, Instant deletedAt) {
}
