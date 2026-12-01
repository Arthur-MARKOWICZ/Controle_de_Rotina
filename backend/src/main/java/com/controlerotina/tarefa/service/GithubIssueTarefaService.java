package com.controlerotina.tarefa.service;

import java.time.Clock;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.controlerotina.integracao.github.client.GithubAppClient;
import com.controlerotina.integracao.github.client.IssueCriada;
import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.controlerotina.shared.exception.ProjetoSemRepoGithubException;
import com.controlerotina.shared.exception.TarefaJaLigadaAIssueException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.dto.CriarIssueGithubRequest;
import com.controlerotina.tarefa.dto.PreviaIssueGithubResponse;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.entity.VinculoIssueGithub;
import com.controlerotina.tarefa.repository.TarefaRepository;

/**
 * Cria no repo do projeto uma issue a partir da tarefa (#106). Nenhuma chamada ao GitHub acontece dentro de
 * transação: lê e valida, chama o GitHub e grava o vínculo com um UPDATE condicional. Se a issue foi criada e
 * não pôde ser ligada (corrida ou falha no banco), tenta fechá-la como "não planejada".
 */
@Service
public class GithubIssueTarefaService {

    private static final Logger log = LoggerFactory.getLogger(GithubIssueTarefaService.class);

    private final TarefaRepository tarefaRepository;
    private final ProjetoRepository projetoRepository;
    private final GithubInstalacaoRepository instalacaoRepository;
    private final GithubAppClient client;
    private final TarefaService tarefaService;
    private final TransactionTemplate leitura;
    private final TransactionTemplate escrita;
    private final Clock clock;

    public GithubIssueTarefaService(
            TarefaRepository tarefaRepository,
            ProjetoRepository projetoRepository,
            GithubInstalacaoRepository instalacaoRepository,
            GithubAppClient client,
            TarefaService tarefaService,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this.tarefaRepository = tarefaRepository;
        this.projetoRepository = projetoRepository;
        this.instalacaoRepository = instalacaoRepository;
        this.client = client;
        this.tarefaService = tarefaService;
        this.leitura = new TransactionTemplate(transactionManager);
        this.leitura.setReadOnly(true);
        this.escrita = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public PreviaIssueGithubResponse previa(UUID usuarioId, UUID tarefaId) {
        Alvo alvo = elegivel(usuarioId, tarefaId);
        RepoGithub repo = repoConferido(alvo);
        String descricao = alvo.descricao() == null ? "" : alvo.descricao();
        return new PreviaIssueGithubResponse(repo.nome(), repo.privado(), alvo.titulo(), descricao);
    }

    public TarefaResponse criar(UUID usuarioId, UUID tarefaId, CriarIssueGithubRequest request) {
        CriarIssueGithubRequest pedido = request == null ? CriarIssueGithubRequest.VAZIO : request;
        Alvo alvo = elegivel(usuarioId, tarefaId);
        String titulo = pedido.titulo() != null ? pedido.titulo() : alvo.titulo();
        String corpo = pedido.corpo() != null ? pedido.corpo() : (alvo.descricao() == null ? "" : alvo.descricao());

        RepoGithub repo = repoConferido(alvo);
        IssueCriada issue = client.criarIssue(alvo.installationId(), repo.nome(), titulo, corpo);

        int linhas;
        try {
            VinculoIssueGithub vinculo = validarResposta(repo.nome(), issue);
            linhas = escrita.execute(status -> tarefaRepository.vincularIssueSeLivre(
                    tarefaId, usuarioId, vinculo.repo(), vinculo.numero(), vinculo.url(), vinculo.issueId(),
                    clock.instant()));
        } catch (RuntimeException e) {
            compensar(alvo.installationId(), repo.nome(), issue.numero());
            throw e;
        }
        if (linhas == 0) {
            compensar(alvo.installationId(), repo.nome(), issue.numero());
            throw new TarefaJaLigadaAIssueException();
        }
        return tarefaService.buscarPorId(usuarioId, tarefaId);
    }

    /** Regras de elegibilidade, na ordem do design (D5). Não chama o GitHub. */
    Alvo elegivel(UUID usuarioId, UUID tarefaId) {
        Alvo alvo = leitura.execute(status -> {
            Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                    .filter(t -> t.getDeletedAt() == null)
                    .orElseThrow(TarefaNaoEncontradaException::new);
            if (tarefa.getGithubRepo() != null) {
                throw new TarefaJaLigadaAIssueException();
            }
            Projeto projeto = tarefa.getProjetoId() == null ? null
                    : projetoRepository.findByIdAndUsuarioId(tarefa.getProjetoId(), usuarioId).orElse(null);
            if (projeto == null || projeto.getStatus() == StatusProjeto.ARQUIVADO || projeto.getGithubRepoId() == null) {
                throw new ProjetoSemRepoGithubException();
            }
            long installationId = instalacaoRepository.findByUsuarioId(usuarioId)
                    .map(GithubInstalacao::getInstallationId)
                    .orElse(-1L);
            return new Alvo(tarefa.getTitulo(), tarefa.getDescricao(),
                    projeto.getGithubRepoId(), projeto.getGithubRepo(), installationId);
        });
        if (!client.disponivel()) {
            throw new IntegracaoGithubIndisponivelException();
        }
        if (alvo.installationId() < 0) {
            log.warn("Projeto com repo do GitHub sem instalação ligada ao usuário");
            throw new ProjetoSemRepoGithubException();
        }
        return alvo;
    }

    /** Busca o repo pelo nome e confere que é o mesmo (id) ligado ao projeto. */
    private RepoGithub repoConferido(Alvo alvo) {
        RepoGithub repo = client.buscarRepositorio(alvo.installationId(), alvo.repoNome());
        if (repo.id() != alvo.repoId()) {
            log.warn("Repo {} agora tem outro id no GitHub; recusando criar issue", alvo.repoNome());
            throw new GithubIndisponivelException();
        }
        return repo;
    }

    private static VinculoIssueGithub validarResposta(String repo, IssueCriada issue) {
        try {
            return VinculoIssueGithub.validar(repo, issue.numero(), issue.url(), issue.id());
        } catch (IllegalArgumentException e) {
            log.warn("GitHub devolveu issue fora do formato esperado ({}#{})", repo, issue.numero());
            throw new GithubIndisponivelException();
        }
    }

    private void compensar(long installationId, String repo, int numero) {
        try {
            client.fecharIssue(installationId, repo, numero);
        } catch (RuntimeException e) {
            log.warn("Issue órfã não fechada: {}#{} ({})", repo, numero, e.getClass().getSimpleName());
        }
    }

    record Alvo(String titulo, String descricao, long repoId, String repoNome, long installationId) {
    }
}
