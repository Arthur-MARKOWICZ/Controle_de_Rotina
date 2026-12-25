package com.controlerotina.tarefa.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;

public interface TarefaRepository extends JpaRepository<Tarefa, UUID>, JpaSpecificationExecutor<Tarefa> {

    Optional<Tarefa> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    List<Tarefa> findByUsuarioIdAndIdIn(UUID usuarioId, Collection<UUID> ids);

    /** Tarefas candidatas a evento no Google Calendar: ativas, com prazo e nos status informados. */
    List<Tarefa> findByUsuarioIdAndDeletedAtIsNullAndPrazoIsNotNullAndStatusIn(
            UUID usuarioId, Collection<StatusTarefa> status);

    /** Trava a linha até o commit: serializa a geração da próxima ocorrência. */
    @Query(value = "SELECT id FROM tarefa WHERE id = :id FOR UPDATE", nativeQuery = true)
    UUID travar(@Param("id") UUID id);

    /** Inclui soft-deleted: sucessora excluída não é recriada. */
    boolean existsByRecorrenciaAnteriorId(UUID recorrenciaAnteriorId);

    boolean existsByParentIdAndDeletedAtIsNull(UUID parentId);

    List<Tarefa> findByParentIdAndDeletedAtIsNull(UUID parentId);

    List<Tarefa> findByParentIdAndDeletedAtIsNullOrderByOrdemAscCreatedAtAsc(UUID parentId);

    List<Tarefa> findByParentIdInAndDeletedAtIsNull(Collection<UUID> parentIds);

    @Query("""
            SELECT COALESCE(MAX(t.ordem), -1)
              FROM Tarefa t
             WHERE t.usuarioId = :usuarioId
               AND t.deletedAt IS NULL
               AND ((:parentId IS NULL AND t.parentId IS NULL) OR t.parentId = :parentId)
            """)
    int findMaxOrdemIrmaos(@Param("usuarioId") UUID usuarioId, @Param("parentId") UUID parentId);

    @Query("""
            SELECT t FROM Tarefa t
             WHERE t.usuarioId = :usuarioId
               AND ((:parentId IS NULL AND t.parentId IS NULL) OR t.parentId = :parentId)
               AND (
                     (:deletadas = true AND t.deletedAt IS NOT NULL)
                     OR
                     (:deletadas = false AND t.deletedAt IS NULL)
                   )
             ORDER BY t.ordem ASC, t.createdAt ASC
            """)
    List<Tarefa> findIrmaosOrdenados(
            @Param("usuarioId") UUID usuarioId,
            @Param("parentId") UUID parentId,
            @Param("deletadas") boolean deletadas
    );

    List<Tarefa> findByParentIdAndDeletedAtIsNotNull(UUID parentId);

    boolean existsByParentIdAndDeletedAtIsNullAndStatusNot(UUID parentId, StatusTarefa status);

    @Query("""
            SELECT COALESCE(SUM(t.duracaoMinutos), 0)
              FROM Tarefa t
             WHERE t.parentId = :parentId
               AND t.deletedAt IS NULL
            """)
    long somarDuracaoFilhosNaoDeletados(@Param("parentId") UUID parentId);

    @Query("""
            SELECT DISTINCT t.parentId
              FROM Tarefa t
             WHERE t.parentId IN :ids
               AND t.deletedAt IS NULL
            """)
    Set<UUID> findParentIdsComFilhosNaoDeletados(@Param("ids") Collection<UUID> ids);

    List<Tarefa> findByUsuarioIdAndDeletedAtIsNullAndStatusIn(
            UUID usuarioId,
            Collection<StatusTarefa> status
    );

    List<Tarefa> findByProjetoIdAndDeletedAtIsNull(UUID projetoId);

    List<Tarefa> findByProjetoIdInAndDeletedAtIsNull(Collection<UUID> projetoIds);

    List<Tarefa> findByIdInAndDeletedAtIsNullAndParentIdIsNull(Collection<UUID> ids);

    List<Tarefa> findByProjetoIdInAndDeletedAtIsNullAndParentIdIsNull(Collection<UUID> projetoIds);

    @Query("""
            SELECT t FROM Tarefa t
             WHERE t.usuarioId = :usuarioId
               AND t.deletedAt IS NULL
               AND t.status <> :finalizada
               AND t.prazo IS NOT NULL
               AND t.prazo >= :inicio
               AND t.prazo < :fim
             ORDER BY t.prazo ASC, t.titulo ASC
            """)
    List<Tarefa> findAtivasComPrazoNoPeriodo(
            @Param("usuarioId") UUID usuarioId,
            @Param("finalizada") StatusTarefa finalizada,
            @Param("inicio") Instant inicio,
            @Param("fim") Instant fim
    );

    @Modifying(clearAutomatically = true)
    @Query("""
            UPDATE Tarefa t
               SET t.status = :novoStatus, t.updatedAt = :agora
             WHERE t.status = :statusAtual
               AND t.prazo < :inicioDoDia
               AND t.deletedAt IS NULL
               AND NOT EXISTS (
                     SELECT 1 FROM Tarefa f
                      WHERE f.parentId = t.id
                        AND f.deletedAt IS NULL
                   )
            """)
    int atualizarStatusQuandoPrazoPassou(
            @Param("statusAtual") StatusTarefa statusAtual,
            @Param("novoStatus") StatusTarefa novoStatus,
            @Param("inicioDoDia") Instant inicioDoDia,
            @Param("agora") Instant agora
    );

    /** Inclui tarefas soft-deleted: anti-loop do webhook de sugestão. */
    boolean existsByUsuarioIdAndGithubIssueId(UUID usuarioId, Long githubIssueId);

    /** Inclui tarefas soft-deleted: segunda chave anti-loop (repo + número). */
    boolean existsByUsuarioIdAndGithubRepoAndGithubIssueNumero(
            UUID usuarioId, String githubRepo, Integer githubIssueNumero);

    /** Tarefa ativa vinculada pelo id global da issue (conclusão via webhook closed). */
    Optional<Tarefa> findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(
            UUID usuarioId, Long githubIssueId);

    /** Fallback ativo: repo normalizado + número da issue. */
    Optional<Tarefa> findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
            UUID usuarioId, String githubRepo, Integer githubIssueNumero);

    /**
     * Grava o vínculo com a issue só se a tarefa do usuário não estiver apagada nem já vinculada.
     * Devolve as linhas afetadas: 0 quando outro pedido venceu (ou a tarefa sumiu) entre a leitura e a escrita.
     */
    @Modifying(clearAutomatically = true)
    @Query("""
            UPDATE Tarefa t
               SET t.githubRepo = :repo,
                   t.githubIssueNumero = :numero,
                   t.githubIssueUrl = :url,
                   t.githubIssueId = :issueId,
                   t.githubIssueAutoErro = NULL,
                   t.updatedAt = :agora
             WHERE t.id = :id
               AND t.usuarioId = :usuarioId
               AND t.deletedAt IS NULL
               AND t.githubRepo IS NULL
            """)
    int vincularIssueSeLivre(
            @Param("id") UUID id,
            @Param("usuarioId") UUID usuarioId,
            @Param("repo") String repo,
            @Param("numero") int numero,
            @Param("url") String url,
            @Param("issueId") long issueId,
            @Param("agora") Instant agora
    );

    /** Registra por que a criação automática de issue falhou; só em tarefa ativa e ainda sem vínculo. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
            UPDATE Tarefa t
               SET t.githubIssueAutoErro = :codigo
             WHERE t.id = :id
               AND t.usuarioId = :usuarioId
               AND t.deletedAt IS NULL
               AND t.githubRepo IS NULL
            """)
    int registrarFalhaIssueAuto(
            @Param("id") UUID id,
            @Param("usuarioId") UUID usuarioId,
            @Param("codigo") String codigo
    );

    /** Páginas do Notion já importadas, inclusive em tarefas apagadas. */
    @Query("SELECT t.notionPageId FROM Tarefa t WHERE t.usuarioId = :usuarioId AND t.notionPageId IS NOT NULL")
    Set<String> findNotionPageIds(@Param("usuarioId") UUID usuarioId);
}
