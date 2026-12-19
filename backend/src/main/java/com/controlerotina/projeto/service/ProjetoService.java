package com.controlerotina.projeto.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.controlerotina.decidir.repository.ItemDecidirRepository;
import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.service.RepositorioGithubService;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.entity.TipoRecursoEspera;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.projeto.dto.AtualizarProjetoRequest;
import com.controlerotina.projeto.dto.CriarProjetoRequest;
import com.controlerotina.projeto.dto.ProjetoResponse;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.projeto.repository.ProjetoSpecs;
import com.controlerotina.objetivo.dto.ObjetivoResumoResponse;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.shared.exception.ConfirmacaoRepositorioPublicoAusenteException;
import com.controlerotina.shared.exception.ProjetoJaArquivadoException;
import com.controlerotina.shared.exception.ProjetoJaAtivoException;
import com.controlerotina.shared.exception.ProjetoNaoEncontradoException;
import com.controlerotina.shared.exception.ProjetoSemRepoGithubException;
import com.controlerotina.shared.exception.RepositorioJaLigadoException;
import com.controlerotina.shared.ordem.Reordenacao;
import com.controlerotina.tag.dto.TagResumoResponse;
import com.controlerotina.tag.service.TagVinculoService;

@Service
public class ProjetoService {

    private final ProjetoRepository projetoRepository;
    private final TagVinculoService tagVinculoService;
    private final ObjetivoVinculoService objetivoVinculoService;
    private final ItemDecidirRepository itemDecidirRepository;
    private final EsperaService esperaService;
    private final RepositorioGithubService repositorioGithubService;
    private final TransactionTemplate leitura;
    private final TransactionTemplate escrita;
    private final Clock clock;

    public ProjetoService(
            ProjetoRepository projetoRepository,
            TagVinculoService tagVinculoService,
            ObjetivoVinculoService objetivoVinculoService,
            ItemDecidirRepository itemDecidirRepository,
            EsperaService esperaService,
            RepositorioGithubService repositorioGithubService,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this.projetoRepository = projetoRepository;
        this.tagVinculoService = tagVinculoService;
        this.objetivoVinculoService = objetivoVinculoService;
        this.itemDecidirRepository = itemDecidirRepository;
        this.esperaService = esperaService;
        this.repositorioGithubService = repositorioGithubService;
        this.leitura = new TransactionTemplate(transactionManager);
        this.leitura.setReadOnly(true);
        this.escrita = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Transactional
    public ProjetoResponse criar(UUID usuarioId, CriarProjetoRequest request) {
        Instant agora = clock.instant();
        Projeto projeto = new Projeto(
                UUID.randomUUID(),
                usuarioId,
                request.nome(),
                request.descricao(),
                StatusProjeto.ATIVO,
                agora,
                agora
        );
        projeto.definirOrdem(projetoRepository.findMaxOrdem(usuarioId) + 1, agora);
        Projeto salvo = projetoRepository.save(projeto);
        projetoRepository.flush();
        List<TagResumoResponse> tags = tagVinculoService.substituirTagsProjeto(
                usuarioId,
                salvo.getId(),
                request.tagIds()
        );
        List<ObjetivoResumoResponse> objetivos = objetivoVinculoService.substituirObjetivosProjeto(
                usuarioId,
                salvo.getId(),
                request.objetivoIds()
        );
        return toResponse(usuarioId, salvo, tags, null, objetivos);
    }

    @Transactional(readOnly = true)
    public Page<ProjetoResponse> listar(
            UUID usuarioId,
            StatusProjeto status,
            List<UUID> tagIds,
            Pageable pageable
    ) {
        List<UUID> filtroTagIds = tagIds == null
                ? List.of()
                : tagIds.stream().filter(Objects::nonNull).distinct().toList();
        StatusProjeto filtroStatus = status != null ? status : StatusProjeto.ATIVO;

        Specification<Projeto> spec = Specification.allOf(
                ProjetoSpecs.doUsuario(usuarioId),
                ProjetoSpecs.comStatus(filtroStatus),
                ProjetoSpecs.comAlgumaTag(filtroTagIds)
        );

        Page<Projeto> page = projetoRepository.findAll(spec, pageable);
        List<UUID> ids = page.getContent().stream().map(Projeto::getId).toList();
        Map<UUID, List<TagResumoResponse>> tagsPorProjeto = tagVinculoService.mapearTagsPorProjeto(ids);
        Map<UUID, List<ObjetivoResumoResponse>> objetivosPorProjeto =
                objetivoVinculoService.mapearObjetivosPorProjeto(ids);
        EsperasDeOrigem esperas = esperaService.enriquecerProjetos(usuarioId, ids);

        List<ProjetoResponse> conteudo = new ArrayList<>();
        for (Projeto p : page.getContent()) {
            List<TagResumoResponse> tags = tagsPorProjeto.getOrDefault(p.getId(), List.of());
            Integer score = filtroTagIds.isEmpty()
                    ? null
                    : TagVinculoService.matchScore(
                            tags.stream().map(TagResumoResponse::id).toList(),
                            filtroTagIds
                    );
            conteudo.add(ProjetoResponse.from(
                    p,
                    tags,
                    score,
                    esperas.de(p.getId()),
                    esperas.bloqueada(p.getId()),
                    objetivosPorProjeto.getOrDefault(p.getId(), List.of())
            ));
        }

        if (filtroTagIds.size() >= 2) {
            conteudo.sort(Comparator
                    .comparing((ProjetoResponse r) -> r.tagMatchScore() == null ? 0 : r.tagMatchScore())
                    .reversed());
        }

        return new PageImpl<>(conteudo, pageable, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ProjetoResponse buscarPorId(UUID usuarioId, UUID id) {
        Projeto projeto = buscarDoUsuario(usuarioId, id);
        return toResponse(
                usuarioId,
                projeto,
                tagVinculoService.listarTagsProjeto(projeto.getId()),
                null,
                objetivoVinculoService.listarObjetivosProjeto(projeto.getId())
        );
    }

    /**
     * Leitura → GitHub → escrita: o repo pedido é confirmado com o GitHub fora de transação, e só então
     * nome, descrição, vínculos e repo são gravados juntos. Erro do GitHub não deixa nada pela metade.
     */
    public ProjetoResponse atualizar(UUID usuarioId, UUID id, AtualizarProjetoRequest request) {
        RepoGithub repoResolvido = null;
        Long repoPedido = request.githubRepoIdPresente() ? request.githubRepoId() : null;
        boolean ligaTarefa = Boolean.TRUE.equals(request.githubCriarTarefaAuto());
        boolean ligaIssue = Boolean.TRUE.equals(request.githubCriarIssueAuto());
        if (repoPedido != null || ligaTarefa || ligaIssue) {
            EstadoGithub atual = leitura.execute(status -> {
                Projeto p = buscarDoUsuario(usuarioId, id);
                return new EstadoGithub(p.getGithubRepoId(), p.isGithubCriarIssueAuto());
            });
            if (repoPedido != null && !repoPedido.equals(atual.repoId())) {
                repoResolvido = repositorioGithubService.resolver(usuarioId, repoPedido);
            }
            Long repoEfetivo = request.githubRepoIdPresente() ? request.githubRepoId() : atual.repoId();
            if ((ligaTarefa || ligaIssue) && repoEfetivo == null) {
                throw new ProjetoSemRepoGithubException();
            }
            // Já ligada e reenviada ligada: não depende do GitHub. Só consulta quando de fato vai ligar.
            boolean issueEstavaLigadaNoMesmoRepo = atual.issueAuto() && repoResolvido == null;
            if (ligaIssue && !issueEstavaLigadaNoMesmoRepo) {
                repositorioGithubService.exigirEscritaEmIssues(usuarioId);
                exigirAckSeRepoPublico(usuarioId, request, repoResolvido, repoEfetivo);
            }
        }
        RepoGithub resolvido = repoResolvido;
        return escrita.execute(status -> gravarAtualizacao(usuarioId, id, request, resolvido));
    }

    private record EstadoGithub(Long repoId, boolean issueAuto) {
    }

    /**
     * Repo privado liga sem ack. Público ou com {@code private} ausente no GitHub (tratado como público)
     * exige {@code githubCriarIssueAutoAckPublico=true}. Ack extra em privado é ignorado.
     */
    private void exigirAckSeRepoPublico(
            UUID usuarioId, AtualizarProjetoRequest request, RepoGithub jaResolvido, Long repoEfetivo) {
        RepoGithub repo = jaResolvido != null
                ? jaResolvido
                : repositorioGithubService.resolver(usuarioId, repoEfetivo);
        if (repo.privado()) {
            return;
        }
        if (!Boolean.TRUE.equals(request.githubCriarIssueAutoAckPublico())) {
            throw new ConfirmacaoRepositorioPublicoAusenteException();
        }
    }

    private ProjetoResponse gravarAtualizacao(
            UUID usuarioId, UUID id, AtualizarProjetoRequest request, RepoGithub repoResolvido) {
        Projeto projeto = buscarDoUsuario(usuarioId, id);
        Instant agora = clock.instant();
        if (request.githubRepoIdPresente()) {
            if (request.githubRepoId() == null) {
                if (projeto.getGithubRepoId() != null) {
                    projeto.desligarRepoGithub(agora);
                }
            } else if (repoResolvido != null) {
                projetoRepository.findByUsuarioIdAndGithubRepoId(usuarioId, repoResolvido.id())
                        .filter(outro -> !outro.getId().equals(projeto.getId()))
                        .ifPresent(outro -> {
                            throw new RepositorioJaLigadoException(outro.getId());
                        });
                // outro repo, outro risco de exposição: as opções só valem se o mesmo pedido as reenviar
                projeto.definirSyncGithub(false, false, agora);
                projeto.ligarRepoGithub(repoResolvido.id(), repoResolvido.nome(), agora);
                projetoRepository.saveAndFlush(projeto);
            }
        }
        if (request.githubCriarTarefaAuto() != null || request.githubCriarIssueAuto() != null) {
            boolean tarefaAuto = request.githubCriarTarefaAuto() != null
                    ? request.githubCriarTarefaAuto() : projeto.isGithubCriarTarefaAuto();
            boolean issueAuto = request.githubCriarIssueAuto() != null
                    ? request.githubCriarIssueAuto() : projeto.isGithubCriarIssueAuto();
            if ((tarefaAuto || issueAuto) && projeto.getGithubRepoId() == null) {
                throw new ProjetoSemRepoGithubException();
            }
            projeto.definirSyncGithub(tarefaAuto, issueAuto, agora);
        }
        projeto.atualizar(request.nome(), request.descricao(), agora);
        List<TagResumoResponse> tags = request.tagIdsPresente()
                ? tagVinculoService.substituirTagsProjeto(usuarioId, projeto.getId(), request.tagIds())
                : tagVinculoService.listarTagsProjeto(projeto.getId());
        List<ObjetivoResumoResponse> objetivos = request.objetivoIdsPresente()
                ? objetivoVinculoService.substituirObjetivosProjeto(
                        usuarioId, projeto.getId(), request.objetivoIds())
                : objetivoVinculoService.listarObjetivosProjeto(projeto.getId());
        return toResponse(usuarioId, projeto, tags, null, objetivos);
    }

    @Transactional
    public ProjetoResponse arquivar(UUID usuarioId, UUID id) {
        Projeto projeto = buscarDoUsuario(usuarioId, id);
        if (projeto.getStatus() == StatusProjeto.ARQUIVADO) {
            throw new ProjetoJaArquivadoException();
        }
        Instant agora = clock.instant();
        projeto.arquivar(agora);
        esperaService.apagarPorRecurso(usuarioId, TipoRecursoEspera.PROJETO, projeto.getId());
        itemDecidirRepository.zerarProjetoId(projeto.getId(), agora);
        return toResponse(
                usuarioId,
                projeto,
                tagVinculoService.listarTagsProjeto(projeto.getId()),
                null,
                objetivoVinculoService.listarObjetivosProjeto(projeto.getId())
        );
    }

    @Transactional
    public ProjetoResponse reativar(UUID usuarioId, UUID id) {
        Projeto projeto = buscarDoUsuario(usuarioId, id);
        if (projeto.getStatus() == StatusProjeto.ATIVO) {
            throw new ProjetoJaAtivoException();
        }
        projeto.reativar(clock.instant());
        return toResponse(
                usuarioId,
                projeto,
                tagVinculoService.listarTagsProjeto(projeto.getId()),
                null,
                objetivoVinculoService.listarObjetivosProjeto(projeto.getId())
        );
    }

    @Transactional
    public void reordenar(UUID usuarioId, List<UUID> ids) {
        List<Projeto> itens = projetoRepository.findAllById(ids);
        if (itens.size() != ids.size() || itens.stream().anyMatch(p -> !p.getUsuarioId().equals(usuarioId))) {
            throw new ProjetoNaoEncontradoException();
        }
        List<Projeto> atuais = projetoRepository.findByUsuarioIdOrderByOrdemAscCreatedAtAsc(usuarioId);
        List<Projeto> reordenados = Reordenacao.aplicar(atuais, ids, Projeto::getId);
        Instant agora = clock.instant();
        for (int i = 0; i < reordenados.size(); i++) {
            reordenados.get(i).definirOrdem(i, agora);
        }
        projetoRepository.saveAll(reordenados);
    }

    private ProjetoResponse toResponse(
            UUID usuarioId,
            Projeto projeto,
            List<TagResumoResponse> tags,
            Integer tagMatchScore,
            List<ObjetivoResumoResponse> objetivos
    ) {
        EsperasDeOrigem esperas = esperaService.enriquecerProjetos(usuarioId, List.of(projeto.getId()));
        return ProjetoResponse.from(
                projeto,
                tags,
                tagMatchScore,
                esperas.de(projeto.getId()),
                esperas.bloqueada(projeto.getId()),
                objetivos
        );
    }

    private Projeto buscarDoUsuario(UUID usuarioId, UUID id) {
        return projetoRepository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(ProjetoNaoEncontradoException::new);
    }
}
