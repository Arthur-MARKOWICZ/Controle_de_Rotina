package com.controlerotina.integracao.github.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.integracao.github.entity.GithubSugestao;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;

public interface GithubSugestaoRepository extends JpaRepository<GithubSugestao, UUID> {

    boolean existsByUsuarioIdAndGithubIssueId(UUID usuarioId, long githubIssueId);

    Optional<GithubSugestao> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    List<GithubSugestao> findByUsuarioIdAndStatusOrderByCreatedAtDesc(
            UUID usuarioId,
            StatusGithubSugestao status
    );

    List<GithubSugestao> findByUsuarioIdAndProjetoIdAndStatusOrderByCreatedAtDesc(
            UUID usuarioId,
            UUID projetoId,
            StatusGithubSugestao status
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from GithubSugestao s
             where s.usuarioId = :usuarioId and s.status = :status
            """)
    int deleteByUsuarioIdAndStatus(
            @Param("usuarioId") UUID usuarioId,
            @Param("status") StatusGithubSugestao status
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from GithubSugestao s
             where s.usuarioId = :usuarioId
               and s.status = :status
               and s.projetoId in :projetoIds
            """)
    int deleteByUsuarioIdAndStatusAndProjetoIdIn(
            @Param("usuarioId") UUID usuarioId,
            @Param("status") StatusGithubSugestao status,
            @Param("projetoIds") Collection<UUID> projetoIds
    );
}
