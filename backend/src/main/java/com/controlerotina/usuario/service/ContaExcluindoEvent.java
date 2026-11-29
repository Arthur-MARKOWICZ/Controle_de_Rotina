package com.controlerotina.usuario.service;

import java.util.UUID;

/**
 * Publicado dentro da transação de exclusão de conta, depois de a senha conferir e antes de apagar.
 * Quem precisa limpar algo fora do banco lê o que precisa aqui e age depois do commit.
 */
public record ContaExcluindoEvent(UUID usuarioId) {
}
