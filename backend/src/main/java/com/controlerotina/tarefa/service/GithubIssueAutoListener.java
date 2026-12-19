package com.controlerotina.tarefa.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.controlerotina.integracao.github.service.RepositorioGithubService;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.controlerotina.shared.exception.PermissaoGithubAusenteException;
import com.controlerotina.shared.exception.ProjetoSemRepoGithubException;
import com.controlerotina.shared.exception.RepositorioForaDaInstalacaoException;
import com.controlerotina.shared.exception.TarefaJaLigadaAIssueException;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

/**
 * Cria a issue automática depois do commit da tarefa, fora da requisição. Nada aqui propaga exceção: a tarefa já
 * existe e o GitHub falhar só deixa o código da falha na tarefa (o usuário usa o fluxo manual).
 */
@Component
public class GithubIssueAutoListener {

    static final String PERMISSAO_AUSENTE = "PERMISSAO_AUSENTE";
    static final String GITHUB_INDISPONIVEL = "GITHUB_INDISPONIVEL";
    static final String PROJETO_SEM_REPO = "PROJETO_SEM_REPO";

    private static final Logger log = LoggerFactory.getLogger(GithubIssueAutoListener.class);

    private final TarefaRepository tarefaRepository;
    private final ProjetoRepository projetoRepository;
    private final GithubIssueTarefaService issueTarefaService;
    private final RepositorioGithubService repositorioGithubService;

    public GithubIssueAutoListener(
            TarefaRepository tarefaRepository,
            ProjetoRepository projetoRepository,
            GithubIssueTarefaService issueTarefaService,
            RepositorioGithubService repositorioGithubService
    ) {
        this.tarefaRepository = tarefaRepository;
        this.projetoRepository = projetoRepository;
        this.issueTarefaService = issueTarefaService;
        this.repositorioGithubService = repositorioGithubService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoCriar(TarefaCriadaEvent evento) {
        try {
            if (deveCriarIssue(evento)) {
                criar(evento.usuarioId(), evento.tarefaId());
            }
        } catch (RuntimeException e) {
            log.warn("Falha inesperada na issue automática da tarefa {} ({})",
                    evento.tarefaId(), e.getClass().getSimpleName());
        }
    }

    private boolean deveCriarIssue(TarefaCriadaEvent evento) {
        Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(evento.tarefaId(), evento.usuarioId())
                .filter(t -> t.getDeletedAt() == null && t.getGithubRepo() == null && t.getProjetoId() != null)
                .orElse(null);
        if (tarefa == null) {
            return false;
        }
        Projeto projeto = projetoRepository.findByIdAndUsuarioId(tarefa.getProjetoId(), evento.usuarioId())
                .orElse(null);
        return projeto != null && projeto.isGithubCriarIssueAuto() && projeto.getGithubRepoId() != null;
    }

    private void criar(UUID usuarioId, UUID tarefaId) {
        try {
            conferirRepoAindaNaInstalacao(usuarioId, tarefaId);
            issueTarefaService.criar(usuarioId, tarefaId, null);
        } catch (TarefaJaLigadaAIssueException e) {
            // outro caminho venceu: não é falha
        } catch (PermissaoGithubAusenteException e) {
            registrar(usuarioId, tarefaId, PERMISSAO_AUSENTE);
        } catch (GithubIndisponivelException | IntegracaoGithubIndisponivelException e) {
            registrar(usuarioId, tarefaId, GITHUB_INDISPONIVEL);
        } catch (ProjetoSemRepoGithubException | RepositorioForaDaInstalacaoException e) {
            registrar(usuarioId, tarefaId, PROJETO_SEM_REPO);
        }
    }

    /**
     * Confere se o repo ainda está na instalação. Repo público segue: a exposição foi confirmada
     * ao ligar {@code githubCriarIssueAuto}.
     */
    private void conferirRepoAindaNaInstalacao(UUID usuarioId, UUID tarefaId) {
        UUID projetoId = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                .map(Tarefa::getProjetoId)
                .orElse(null);
        if (projetoId == null) {
            return;
        }
        Long repoId = projetoRepository.findByIdAndUsuarioId(projetoId, usuarioId)
                .map(Projeto::getGithubRepoId)
                .orElse(null);
        if (repoId == null) {
            return;
        }
        repositorioGithubService.resolver(usuarioId, repoId);
    }

    private void registrar(UUID usuarioId, UUID tarefaId, String codigo) {
        log.warn("Issue automática não criada para a tarefa {}: {}", tarefaId, codigo);
        tarefaRepository.registrarFalhaIssueAuto(tarefaId, usuarioId, codigo);
    }
}
