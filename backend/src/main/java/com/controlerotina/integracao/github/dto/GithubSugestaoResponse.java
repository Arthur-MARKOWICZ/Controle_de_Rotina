package com.controlerotina.integracao.github.dto;

import java.time.Instant;
import java.util.UUID;

import com.controlerotina.integracao.github.entity.GithubSugestao;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;

public record GithubSugestaoResponse(
        UUID id,
        UUID projetoId,
        String projetoNome,
        String githubRepo,
        int githubIssueNumero,
        long githubIssueId,
        String titulo,
        String corpo,
        String url,
        StatusGithubSugestao status,
        Instant createdAt,
        Instant updatedAt
) {

    /** Rótulo estável quando o projeto sumiu ou não é acessível ao titular. */
    public static final String PROJETO_REMOVIDO = "(projeto removido)";

    public static GithubSugestaoResponse de(GithubSugestao sugestao, String projetoNome) {
        return new GithubSugestaoResponse(
                sugestao.getId(),
                sugestao.getProjetoId(),
                projetoNome,
                sugestao.getGithubRepo(),
                sugestao.getGithubIssueNumero(),
                sugestao.getGithubIssueId(),
                sugestao.getTitulo(),
                sugestao.getCorpo(),
                sugestao.getUrl(),
                sugestao.getStatus(),
                sugestao.getCreatedAt(),
                sugestao.getUpdatedAt()
        );
    }
}
