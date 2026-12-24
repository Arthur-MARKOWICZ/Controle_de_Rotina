package com.controlerotina.capacidade.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.controlerotina.capacidade.entity.JanelaHorario;

public interface JanelaHorarioRepository extends JpaRepository<JanelaHorario, UUID> {

    List<JanelaHorario> findByUsuarioId(UUID usuarioId);
}
