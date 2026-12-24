package com.controlerotina.execucao.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.controlerotina.execucao.entity.ExecucaoPausa;

public interface ExecucaoPausaRepository extends JpaRepository<ExecucaoPausa, UUID> {

    Optional<ExecucaoPausa> findByExecucaoIdAndEncerradoEmIsNull(UUID execucaoId);

    List<ExecucaoPausa> findByExecucaoIdOrderByIniciadoEmAsc(UUID execucaoId);

    List<ExecucaoPausa> findByExecucaoIdIn(Collection<UUID> execucaoIds);

    List<ExecucaoPausa> findByUsuarioIdOrderByCreatedAtAsc(UUID usuarioId);
}
