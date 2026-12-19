package com.controlerotina.projeto.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;

public interface ProjetoRepository extends JpaRepository<Projeto, UUID>, JpaSpecificationExecutor<Projeto> {

    Optional<Projeto> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    List<Projeto> findByUsuarioIdAndIdIn(UUID usuarioId, Collection<UUID> ids);

    Page<Projeto> findByUsuarioIdAndStatus(UUID usuarioId, StatusProjeto status, Pageable pageable);

    List<Projeto> findByUsuarioIdOrderByOrdemAscCreatedAtAsc(UUID usuarioId);

    @Query("""
            SELECT COALESCE(MAX(p.ordem), -1)
              FROM Projeto p
             WHERE p.usuarioId = :usuarioId
            """)
    int findMaxOrdem(@Param("usuarioId") UUID usuarioId);

    Optional<Projeto> findByUsuarioIdAndGithubRepoId(UUID usuarioId, Long githubRepoId);

    /** Desliga o repo de todos os projetos do usuário (desconexão da conta GitHub). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Projeto p
               set p.githubRepoId = null, p.githubRepo = null,
                   p.githubCriarTarefaAuto = false, p.githubCriarIssueAuto = false, p.updatedAt = :agora
             where p.usuarioId = :usuarioId and p.githubRepoId is not null
            """)
    int desligarReposGithub(@Param("usuarioId") UUID usuarioId, @Param("agora") Instant agora);

    /** Desliga só os repos indicados (installation_repositories.removed). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Projeto p
               set p.githubRepoId = null, p.githubRepo = null,
                   p.githubCriarTarefaAuto = false, p.githubCriarIssueAuto = false, p.updatedAt = :agora
             where p.usuarioId = :usuarioId and p.githubRepoId in :repoIds
            """)
    int desligarReposGithubPorIds(
            @Param("usuarioId") UUID usuarioId,
            @Param("repoIds") Collection<Long> repoIds,
            @Param("agora") Instant agora
    );

    List<Projeto> findByUsuarioIdAndGithubRepoIdIn(UUID usuarioId, Collection<Long> githubRepoIds);
}
