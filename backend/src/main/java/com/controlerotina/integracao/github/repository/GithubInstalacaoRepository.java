package com.controlerotina.integracao.github.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.controlerotina.integracao.github.entity.GithubInstalacao;

public interface GithubInstalacaoRepository extends JpaRepository<GithubInstalacao, UUID> {

    Optional<GithubInstalacao> findByUsuarioId(UUID usuarioId);

    Optional<GithubInstalacao> findByInstallationId(long installationId);
}
