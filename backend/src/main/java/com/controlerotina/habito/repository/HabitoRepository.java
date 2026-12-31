package com.controlerotina.habito.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;

public interface HabitoRepository extends JpaRepository<Habito, UUID>, JpaSpecificationExecutor<Habito> {

    Optional<Habito> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    List<Habito> findByIdInAndDeletedAtIsNull(Collection<UUID> ids);

    List<Habito> findByUsuarioIdAndStatusAndDeletedAtIsNull(UUID usuarioId, StatusHabito status);

    Page<Habito> findByUsuarioIdAndDeletedAtIsNull(UUID usuarioId, Pageable pageable);

    Page<Habito> findByUsuarioIdAndStatusAndDeletedAtIsNull(
            UUID usuarioId,
            StatusHabito status,
            Pageable pageable
    );

    Page<Habito> findByUsuarioId(UUID usuarioId, Pageable pageable);

    Page<Habito> findByUsuarioIdAndStatus(UUID usuarioId, StatusHabito status, Pageable pageable);

    Page<Habito> findByUsuarioIdAndDeletedAtIsNotNull(UUID usuarioId, Pageable pageable);

    Page<Habito> findByUsuarioIdAndStatusAndDeletedAtIsNotNull(
            UUID usuarioId,
            StatusHabito status,
            Pageable pageable
    );

    List<Habito> findByUsuarioIdAndDeletedAtIsNullOrderByOrdemAscCreatedAtAsc(UUID usuarioId);

    List<Habito> findByUsuarioIdAndDeletedAtIsNotNullOrderByOrdemAscCreatedAtAsc(UUID usuarioId);

    boolean existsByUsuarioIdAndTituloIgnoreCaseAndDeletedAtIsNull(UUID usuarioId, String titulo);

    boolean existsByUsuarioIdAndTituloIgnoreCaseAndIdNotAndDeletedAtIsNull(
            UUID usuarioId, String titulo, UUID id);

    @Query("""
            SELECT COALESCE(MAX(h.ordem), -1)
              FROM Habito h
             WHERE h.usuarioId = :usuarioId
               AND h.deletedAt IS NULL
            """)
    int findMaxOrdemAtivos(@Param("usuarioId") UUID usuarioId);

    /** Inclui excluídos: a soma da meta continua depois que o hábito fonte é apagado. */
    @Query("""
            SELECT new com.controlerotina.habito.repository.HabitoFonteLinha(h.id, h.titulo, h.unidade, h.deletedAt)
              FROM Habito h
             WHERE h.id IN :ids
            """)
    List<HabitoFonteLinha> listarFontes(@Param("ids") Collection<UUID> ids);
}
