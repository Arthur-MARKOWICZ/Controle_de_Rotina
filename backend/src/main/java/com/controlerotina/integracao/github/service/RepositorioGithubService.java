package com.controlerotina.integracao.github.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.controlerotina.integracao.github.client.GithubAppClient;
import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.shared.exception.GithubNaoConectadoException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.controlerotina.shared.exception.PermissaoGithubAusenteException;
import com.controlerotina.shared.exception.RepositorioForaDaInstalacaoException;

/**
 * Repositórios que a instalação do usuário acessa. Sem transação: só lê o vínculo e chama o GitHub,
 * para poder ser usado entre a leitura e a escrita do {@code ProjetoService}.
 */
@Service
public class RepositorioGithubService {

    private final GithubInstalacaoRepository instalacaoRepository;
    private final GithubAppClient client;

    public RepositorioGithubService(GithubInstalacaoRepository instalacaoRepository, GithubAppClient client) {
        this.instalacaoRepository = instalacaoRepository;
        this.client = client;
    }

    public List<RepoGithub> listar(UUID usuarioId) {
        if (!client.disponivel()) {
            throw new IntegracaoGithubIndisponivelException();
        }
        GithubInstalacao instalacao = instalacaoRepository.findByUsuarioId(usuarioId)
                .orElseThrow(GithubNaoConectadoException::new);
        return client.listarRepositorios(instalacao.getInstallationId());
    }

    /** Confirma que a instalação do usuário acessa o repo e devolve id e nome canônico. */
    public RepoGithub resolver(UUID usuarioId, long repoId) {
        return listar(usuarioId).stream()
                .filter(repo -> repo.id() == repoId)
                .findFirst()
                .orElseThrow(() -> new RepositorioForaDaInstalacaoException(repoId));
    }

    /** 422 se a instalação do usuário não tem escrita em issues; 502 se o GitHub não responde. */
    public void exigirEscritaEmIssues(UUID usuarioId) {
        if (!client.disponivel()) {
            throw new IntegracaoGithubIndisponivelException();
        }
        GithubInstalacao instalacao = instalacaoRepository.findByUsuarioId(usuarioId)
                .orElseThrow(GithubNaoConectadoException::new);
        boolean escrita = client.buscarInstalacao(instalacao.getInstallationId())
                .orElseThrow(GithubNaoConectadoException::new)
                .issuesEscrita();
        if (!escrita) {
            throw PermissaoGithubAusenteException.aoLigar();
        }
    }
}
