package com.controlerotina.integracao.github.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.integracao.github.dto.AceitarSugestaoRequest;
import com.controlerotina.integracao.github.dto.GithubSugestaoResponse;
import com.controlerotina.integracao.github.entity.GithubSugestao;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;
import com.controlerotina.integracao.github.repository.GithubSugestaoRepository;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubSugestaoJaProcessadaException;
import com.controlerotina.shared.exception.GithubSugestaoNaoEncontradaException;
import com.controlerotina.shared.exception.GithubSugestaoRepositorioNaoLigadoException;
import com.controlerotina.shared.exception.ProjetoArquivadoException;
import com.controlerotina.shared.exception.ProjetoNaoEncontradoException;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class GithubSugestaoService {

    private static final Prioridade PRIORIDADE_DEFAULT = Prioridade.MEDIA;
    private static final int DURACAO_MINUTOS_DEFAULT = 30;

    private final GithubSugestaoRepository sugestaoRepository;
    private final ProjetoRepository projetoRepository;
    private final TarefaRepository tarefaRepository;
    private final Clock clock;

    public GithubSugestaoService(
            GithubSugestaoRepository sugestaoRepository,
            ProjetoRepository projetoRepository,
            TarefaRepository tarefaRepository,
            Clock clock
    ) {
        this.sugestaoRepository = sugestaoRepository;
        this.projetoRepository = projetoRepository;
        this.tarefaRepository = tarefaRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<GithubSugestaoResponse> listar(UUID usuarioId, UUID projetoId) {
        List<GithubSugestao> sugestoes = projetoId == null
                ? sugestaoRepository.findByUsuarioIdAndStatusOrderByCreatedAtDesc(
                        usuarioId, StatusGithubSugestao.PENDENTE)
                : sugestaoRepository.findByUsuarioIdAndProjetoIdAndStatusOrderByCreatedAtDesc(
                        usuarioId, projetoId, StatusGithubSugestao.PENDENTE);
        return sugestoes.stream().map(GithubSugestaoResponse::de).toList();
    }

    @Transactional
    public TarefaResponse aceitar(UUID usuarioId, UUID id, AceitarSugestaoRequest request) {
        GithubSugestao sugestao = buscarDoUsuario(usuarioId, id);
        if (sugestao.getStatus() != StatusGithubSugestao.PENDENTE) {
            throw new GithubSugestaoJaProcessadaException();
        }

        Instant agora = clock.instant();
        Projeto projeto = validarProjetoAtivoParaVinculo(usuarioId, sugestao.getProjetoId());
        if (projeto.getGithubRepoId() == null) {
            throw new GithubSugestaoRepositorioNaoLigadoException();
        }

        Prioridade prioridade = request != null && request.prioridade() != null
                ? request.prioridade()
                : PRIORIDADE_DEFAULT;
        int duracaoMinutos = request != null && request.duracaoMinutos() != null
                ? request.duracaoMinutos()
                : DURACAO_MINUTOS_DEFAULT;

        Tarefa tarefa = new Tarefa(
                UUID.randomUUID(),
                usuarioId,
                sugestao.getTitulo(),
                sugestao.getCorpo(),
                prioridade,
                null,
                StatusTarefa.PENDENTE,
                duracaoMinutos,
                agora,
                agora
        );
        tarefa.definirProjetoId(sugestao.getProjetoId(), agora);
        tarefa.definirOrdem(
                tarefaRepository.findMaxOrdemIrmaos(usuarioId, null) + 1,
                agora
        );
        tarefa.vincularIssueGithub(
                sugestao.getGithubRepo(),
                sugestao.getGithubIssueNumero(),
                sugestao.getUrl(),
                sugestao.getGithubIssueId(),
                agora
        );

        Tarefa salva = tarefaRepository.save(tarefa);
        sugestao.marcarAceita(agora);
        sugestaoRepository.save(sugestao);

        return TarefaResponse.from(salva, projeto.getNome());
    }

    @Transactional
    public void descartar(UUID usuarioId, UUID id) {
        GithubSugestao sugestao = buscarDoUsuario(usuarioId, id);
        if (sugestao.getStatus() != StatusGithubSugestao.PENDENTE) {
            throw new GithubSugestaoJaProcessadaException();
        }
        sugestao.marcarDescartada(clock.instant());
        sugestaoRepository.save(sugestao);
    }

    private GithubSugestao buscarDoUsuario(UUID usuarioId, UUID id) {
        return sugestaoRepository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(GithubSugestaoNaoEncontradaException::new);
    }

    private Projeto validarProjetoAtivoParaVinculo(UUID usuarioId, UUID projetoId) {
        Projeto projeto = projetoRepository.findByIdAndUsuarioId(projetoId, usuarioId)
                .orElseThrow(ProjetoNaoEncontradoException::new);
        if (projeto.getStatus() == StatusProjeto.ARQUIVADO) {
            throw new ProjetoArquivadoException();
        }
        return projeto;
    }
}
