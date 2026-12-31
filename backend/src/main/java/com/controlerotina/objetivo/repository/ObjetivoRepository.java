package com.controlerotina.objetivo.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.controlerotina.objetivo.entity.Objetivo;

import jakarta.persistence.LockModeType;

public interface ObjetivoRepository extends JpaRepository<Objetivo, UUID>, JpaSpecificationExecutor<Objetivo> {

    Optional<Objetivo> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    /** {@code SELECT ... FOR UPDATE} na linha da meta. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Objetivo o where o.id = :id and o.usuarioId = :usuarioId")
    Optional<Objetivo> travar(UUID id, UUID usuarioId);

    List<Objetivo> findByUsuarioIdAndIdIn(UUID usuarioId, Collection<UUID> ids);

    List<Objetivo> findByUsuarioIdOrderById(UUID usuarioId);

    /** Alguma dessas metas soma o alvo deste hábito? */
    boolean existsByIdInAndAlvoHabitoId(Collection<UUID> ids, UUID alvoHabitoId);
}
