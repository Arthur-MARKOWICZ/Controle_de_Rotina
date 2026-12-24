package com.controlerotina.integracao.notion.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Token de integração interna do usuário (V45). Só o upsert do repositório o escreve. */
@Entity
@Table(name = "notion_conexao")
public class NotionConexao {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    /** Cifrado. Nunca sai em DTO, log ou export. */
    @Column(name = "token_cifrado", nullable = false)
    private String tokenCifrado;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected NotionConexao() {
    }

    public String getTokenCifrado() {
        return tokenCifrado;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
