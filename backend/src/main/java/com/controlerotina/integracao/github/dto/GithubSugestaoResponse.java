package com.controlerotina.integracao.github.dto;

import java.time.Instant;
import java.util.UUID;

import com.controlerotina.integracao.github.entity.GithubSugestao;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;

public record GithubSugestaoResponse(
        UUID id,
        UUID projetoId,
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

    public static GithubSugestaoResponse de(GithubSugestao sugestao) {
        return new GithubSugestaoResponse(
                sugestao.getId(),
                sugestao.getProjetoId(),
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
