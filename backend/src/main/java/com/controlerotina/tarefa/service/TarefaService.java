package com.controlerotina.tarefa.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.decidir.repository.ItemDecidirRepository;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.entity.TipoRecursoEspera;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.planner.service.PropostaGeracaoService;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.AtrasadaComPrazoFuturoException;
import com.controlerotina.shared.exception.CampoTextoTarefaInvalidoException;
import com.controlerotina.shared.exception.DuracaoPaiComFilhosException;
import com.controlerotina.shared.exception.PrazoNoPassadoException;
import com.controlerotina.shared.exception.ProjetoArquivadoException;
import com.controlerotina.shared.exception.ProjetoNaoEncontradoException;
import com.controlerotina.shared.exception.ProximaOcorrenciaInvalidaException;
import com.controlerotina.shared.exception.RecorrenciaSemPrazoException;
import com.controlerotina.shared.exception.SubtarefaRecorrenteException;
import com.controlerotina.shared.exception.ReordenacaoInvalidaException;
import com.controlerotina.objetivo.dto.ObjetivoResumoResponse;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.shared.exception.SubtarefaObjetivoException;
import com.controlerotina.shared.exception.TarefaBloqueadaException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.shared.ordem.Reordenacao;
import com.controlerotina.tag.dto.TagResumoResponse;
import com.controlerotina.tag.service.TagVinculoService;
import com.controlerotina.tarefa.dto.AtualizarTarefaRequest;
import com.controlerotina.tarefa.dto.CriarTarefaRequest;
import com.controlerotina.tarefa.dto.TarefaFiltro;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.Recorrencia;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class TarefaService {

    private static final Prioridade PRIORIDADE_DEFAULT = Prioridade.MEDIA;
    private static final int DURACAO_MINUTOS_DEFAULT = 30;

    private final TarefaLeitura leitura;
    private final TarefaHierarquia hierarquia;
    private final TarefaRepository tarefaRepository;
    private final ProjetoRepository projetoRepository;
    private final PropostaGeracaoService propostaGeracaoService;
    private final ExecucaoRepository execucaoRepository;
    private final TagVinculoService tagVinculoService;
    private final ObjetivoVinculoService objetivoVinculoService;
    private final ItemDecidirRepository itemDecidirRepository;
    private final EsperaService esperaService;
    private final TarefaRecorrenciaService recorrenciaService;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;

    public TarefaService(
            TarefaRepository tarefaRepository,
            ProjetoRepository projetoRepository,
            PropostaGeracaoService propostaGeracaoService,
            ExecucaoRepository execucaoRepository,
            TagVinculoService tagVinculoService,
            ObjetivoVinculoService objetivoVinculoService,
            ItemDecidirRepository itemDecidirRepository,
            EsperaService esperaService,
            TarefaRecorrenciaService recorrenciaService,
            Clock clock,
            ApplicationEventPublisher eventos
    ) {
        this.tarefaRepository = tarefaRepository;
        this.projetoRepository = projetoRepository;
        this.propostaGeracaoService = propostaGeracaoService;
        this.execucaoRepository = execucaoRepository;
        this.tagVinculoService = tagVinculoService;
        this.objetivoVinculoService = objetivoVinculoService;
        this.itemDecidirRepository = itemDecidirRepository;
        this.esperaService = esperaService;
        this.recorrenciaService = recorrenciaService;
        this.clock = clock;
        this.eventos = eventos;
        this.leitura = new TarefaLeitura(
                tarefaRepository, projetoRepository, execucaoRepository,
                tagVinculoService, objetivoVinculoService, esperaService);
        this.hierarquia = new TarefaHierarquia(
                tarefaRepository, execucaoRepository, itemDecidirRepository, esperaService,
                recorrenciaService, clock);
    }

    @Transactional
    public TarefaResponse criar(UUID usuarioId, CriarTarefaRequest request) {
        eventos.publishEvent(new TarefaAlteradaEvent(usuarioId));
        Instant agora = clock.instant();
        if (request.prazo() != null && request.prazo().isBefore(agora)) {
            throw new PrazoNoPassadoException();
        }
        return inserir(usuarioId, request, agora, true);
    }

    /**
     * Uma linha de importação: prazo que venceu durante o lote é descartado. Não replaneja nem publica eventos:
     * quem chama publica um {@link TarefaAlteradaEvent} e replaneja uma vez no fim
     * ({@link PropostaGeracaoService#gerarSeAlgumaNaJanelaAprovada}). Sem projeto, não há issue automática.
     */
    @Transactional
    public TarefaResponse criarImportada(UUID usuarioId, String titulo, Instant prazo, int duracaoMinutos) {
        Instant agora = clock.instant();
        return inserir(usuarioId, new CriarTarefaRequest(titulo, null, null,
                prazo != null && prazo.isBefore(agora) ? null : prazo, duracaoMinutos,
                null, null, null, null, null, null), agora, false);
    }

    private TarefaResponse inserir(UUID usuarioId, CriarTarefaRequest request, Instant agora, boolean avulsa) {
        if (request.recorrencia() != null) {
            validarRecorrencia(request.parentId(), request.prazo());
        }

        Tarefa pai = request.parentId() == null
                ? null
                : hierarquia.carregarPaiParaSubtarefa(usuarioId, request.parentId());

        Prioridade prioridade = request.prioridade() != null ? request.prioridade() : PRIORIDADE_DEFAULT;
        int duracaoMinutos = request.duracaoMinutos() != null
                ? request.duracaoMinutos()
                : DURACAO_MINUTOS_DEFAULT;

        UUID projetoId = request.projetoId();
        String projetoNome = null;
        if (projetoId != null) {
            projetoNome = validarProjetoAtivoParaVinculo(usuarioId, projetoId).getNome();
        } else if (pai != null && pai.getProjetoId() != null) {
            projetoId = pai.getProjetoId();
            projetoNome = leitura.nomeDoProjeto(projetoId);
        }

        Tarefa tarefa = new Tarefa(
                UUID.randomUUID(),
                usuarioId,
                request.titulo(),
                request.descricao(),
                prioridade,
                request.prazo(),
                StatusTarefa.PENDENTE,
                duracaoMinutos,
                agora,
                agora
        );
        if (projetoId != null) {
            tarefa.definirProjetoId(projetoId, agora);
        }
        if (pai != null) {
            tarefa.definirParentId(pai.getId());
        }
        if (request.recorrencia() != null) {
            tarefa.definirRecorrencia(
                    request.recorrencia(),
                    !Boolean.FALSE.equals(request.recorrenciaCopiarSubtarefas()),
                    diaDoMes(request.prazo()));
        }
        tarefa.definirOrdem(
                tarefaRepository.findMaxOrdemIrmaos(usuarioId, pai == null ? null : pai.getId()) + 1,
                agora
        );

        Tarefa salva = tarefaRepository.save(tarefa);
        tarefaRepository.flush();
        if (pai != null && pai.getStatus() == StatusTarefa.FINALIZADA) {
            pai.atualizar(null, null, null, null, StatusTarefa.PENDENTE, null, agora);
        }
        if (pai != null) {
            hierarquia.recomputarDuracaoPai(pai);
        }
        recusarObjetivosEmSubtarefa(salva.getParentId(), request.objetivoIds());
        List<TagResumoResponse> tags = tagVinculoService.substituirTagsTarefa(
                usuarioId,
                salva.getId(),
                request.tagIds()
        );
        List<ObjetivoResumoResponse> objetivos = objetivoVinculoService.substituirObjetivosTarefa(
                usuarioId,
                salva.getId(),
                request.objetivoIds()
        );
        if (avulsa) {
            propostaGeracaoService.gerarSeTarefaNaJanelaAprovada(usuarioId, salva.getPrazo());
            TarefaCriadaEvent.publicar(eventos, usuarioId, salva.getId());
        }
        EsperasDeOrigem esperas = esperaService.enriquecerTarefas(usuarioId, List.of(salva));
        return TarefaResponse.from(
                salva,
                projetoNome,
                salva.getDuracaoMinutos(),
                tags,
                null,
                pai == null ? null : pai.getTitulo(),
                false,
                esperas.de(salva.getId()),
                esperas.bloqueada(salva.getId()),
                objetivos
        );
    }

    @Transactional(readOnly = true)
    public Page<TarefaResponse> listar(UUID usuarioId, TarefaFiltro filtro, Pageable pageable) {
        return leitura.listar(usuarioId, filtro, pageable);
    }

    @Transactional(readOnly = true)
    public List<UUID> listarIdsDoFiltro(UUID usuarioId, TarefaFiltro filtro) {
        return leitura.listarIds(usuarioId, filtro);
    }

    @Transactional(readOnly = true)
    public TarefaResponse buscarPorId(UUID usuarioId, UUID id) {
        Tarefa tarefa = buscarDoUsuario(usuarioId, id);
        return leitura.toResponse(
                usuarioId,
                tarefa,
                tagVinculoService.listarTagsTarefa(tarefa.getId()),
                objetivoVinculoService.listarObjetivosTarefa(tarefa.getId())
        );
    }

    /** noRollbackFor: espera recusa antes de mutar; webhook closed engole e mantém a delivery. */
    @Transactional(noRollbackFor = TarefaBloqueadaException.class)
    public TarefaResponse atualizar(UUID usuarioId, UUID id, AtualizarTarefaRequest request) {
        Tarefa tarefa = buscarDoUsuario(usuarioId, id);
        eventos.publishEvent(new TarefaAlteradaEvent(usuarioId));
        recusarObjetivosEmSubtarefa(
                tarefa.getParentId(),
                request.objetivoIdsPresente() ? request.objetivoIds() : null
        );
        Instant agora = clock.instant();

        validarCamposTexto(request);
        if (request.duracaoMinutos() != null
                && tarefaRepository.existsByParentIdAndDeletedAtIsNull(tarefa.getId())) {
            throw new DuracaoPaiComFilhosException();
        }

        Instant prazoFinal = request.prazo() != null ? request.prazo() : tarefa.getPrazo();
        StatusTarefa statusFinal = request.status() != null ? request.status() : tarefa.getStatus();

        if (request.prazo() != null && request.prazo().isBefore(agora)) {
            throw new PrazoNoPassadoException();
        }

        boolean prazoMovidoParaFuturo = request.prazo() != null
                && prazoFinal != null
                && !prazoFinal.isBefore(agora);
        if (prazoMovidoParaFuturo && request.status() == null && statusFinal == StatusTarefa.ATRASADA) {
            statusFinal = StatusTarefa.PENDENTE;
        }

        if (statusFinal == StatusTarefa.ATRASADA
                && (prazoFinal == null || !prazoFinal.isBefore(agora))) {
            throw new AtrasadaComPrazoFuturoException();
        }

        StatusTarefa statusParaGravar = statusMudou(tarefa.getStatus(), statusFinal, request.status())
                ? statusFinal
                : null;

        if (statusParaGravar == StatusTarefa.FINALIZADA) {
            esperaService.garantirTarefaNaoBloqueada(usuarioId, tarefa);
        }

        Recorrencia recorrencia = request.recorrenciaPresente() ? request.recorrencia() : tarefa.getRecorrencia();
        if (request.recorrenciaPresente() && recorrencia != null) {
            validarRecorrencia(tarefa.getParentId(), prazoFinal);
        }
        boolean pular = Boolean.TRUE.equals(request.proximaOcorrencia());
        if (pular && (request.status() != StatusTarefa.CANCELADA || recorrencia == null)) {
            throw new ProximaOcorrenciaInvalidaException();
        }
        // Cancelar sem pular encerra a série: sem a regra, reabrir ou concluir depois não a retoma.
        if (request.status() == StatusTarefa.CANCELADA && !pular) {
            recorrencia = null;
        }
        StatusTarefa statusAntes = tarefa.getStatus();
        aplicarRecorrencia(tarefa, request, recorrencia, prazoFinal);

        tarefa.atualizar(
                request.titulo(),
                request.descricao(),
                request.prioridade(),
                request.prazo(),
                statusParaGravar,
                request.duracaoMinutos(),
                agora
        );
        if (request.projetoIdPresente()) {
            aplicarVinculoProjeto(usuarioId, tarefa, request.projetoId(), agora);
        }

        List<TagResumoResponse> tags = request.tagIdsPresente()
                ? tagVinculoService.substituirTagsTarefa(usuarioId, tarefa.getId(), request.tagIds())
                : tagVinculoService.listarTagsTarefa(tarefa.getId());
        List<ObjetivoResumoResponse> objetivos = request.objetivoIdsPresente()
                ? objetivoVinculoService.substituirObjetivosTarefa(
                        usuarioId, tarefa.getId(), request.objetivoIds())
                : objetivoVinculoService.listarObjetivosTarefa(tarefa.getId());

        if (request.duracaoMinutos() != null && tarefa.getParentId() != null) {
            tarefaRepository.flush();
            hierarquia.recomputarDuracaoPaiPorId(tarefa.getParentId());
        }

        // Depois de projeto e tags: finalizar o pai copia as subtarefas, que já precisam estar como o pedido deixou.
        hierarquia.aplicarCascataDeStatus(tarefa, request.status(), agora);

        boolean concluiu = statusAntes != StatusTarefa.FINALIZADA && tarefa.getStatus() == StatusTarefa.FINALIZADA;
        if (concluiu || pular) {
            recorrenciaService.gerarProxima(tarefa);
        }

        return leitura.toResponse(usuarioId, tarefa, tags, objetivos);
    }

    private static void validarRecorrencia(UUID parentId, Instant prazo) {
        if (parentId != null) {
            throw new SubtarefaRecorrenteException();
        }
        if (prazo == null) {
            throw new RecorrenciaSemPrazoException();
        }
    }

    /** O dia âncora só é redefinido quando muda a regra ou a data do prazo (a web reenvia os dois a cada salvar). */
    private static void aplicarRecorrencia(
            Tarefa tarefa,
            AtualizarTarefaRequest request,
            Recorrencia recorrencia,
            Instant prazoFinal
    ) {
        if (recorrencia == null) {
            tarefa.definirRecorrencia(null, false, null);
            return;
        }
        boolean copiar = request.recorrenciaCopiarSubtarefas() != null
                ? request.recorrenciaCopiarSubtarefas()
                : tarefa.getRecorrencia() == null || tarefa.isRecorrenciaCopiarSubtarefas();
        boolean redefinirDia = recorrencia != tarefa.getRecorrencia()
                || !dataBrt(prazoFinal).equals(dataBrt(tarefa.getPrazo()));
        tarefa.definirRecorrencia(
                recorrencia, copiar, redefinirDia ? diaDoMes(prazoFinal) : tarefa.getRecorrenciaDiaMes());
    }

    private static LocalDate dataBrt(Instant instante) {
        return instante.atZone(PeriodoBRT.ZONE).toLocalDate();
    }

    private static int diaDoMes(Instant prazo) {
        return dataBrt(prazo).getDayOfMonth();
    }

    private void aplicarVinculoProjeto(UUID usuarioId, Tarefa tarefa, UUID novoProjetoId, Instant agora) {
        if (novoProjetoId == null) {
            tarefa.definirProjetoId(null, agora);
            return;
        }
        if (novoProjetoId.equals(tarefa.getProjetoId())) {
            return;
        }
        validarProjetoAtivoParaVinculo(usuarioId, novoProjetoId);
        tarefa.definirProjetoId(novoProjetoId, agora);
    }

    private Projeto validarProjetoAtivoParaVinculo(UUID usuarioId, UUID projetoId) {
        Projeto projeto = projetoRepository.findByIdAndUsuarioId(projetoId, usuarioId)
                .orElseThrow(ProjetoNaoEncontradoException::new);
        if (projeto.getStatus() == StatusProjeto.ARQUIVADO) {
            throw new ProjetoArquivadoException();
        }
        return projeto;
    }

    private static void recusarObjetivosEmSubtarefa(UUID parentId, List<UUID> objetivoIds) {
        if (parentId != null && objetivoIds != null && !objetivoIds.isEmpty()) {
            throw new SubtarefaObjetivoException();
        }
    }

    private static boolean statusMudou(
            StatusTarefa atual,
            StatusTarefa statusFinal,
            StatusTarefa statusSolicitado
    ) {
        return statusSolicitado != null || statusFinal != atual;
    }

    @Transactional
    public void excluir(UUID usuarioId, UUID id) {
        Tarefa tarefa = buscarDoUsuario(usuarioId, id);
        eventos.publishEvent(new TarefaAlteradaEvent(usuarioId));
        if (tarefa.getDeletedAt() != null) {
            throw new TarefaNaoEncontradaException();
        }
        Instant agora = clock.instant();
        UUID parentId = tarefa.getParentId();
        tarefa.softDelete(agora);
        esperaService.apagarPorRecurso(usuarioId, TipoRecursoEspera.TAREFA, tarefa.getId());
        itemDecidirRepository.reabrirPorTarefa(usuarioId, tarefa.getId(), agora);
        if (parentId == null) {
            hierarquia.excluirFilhosAtivos(usuarioId, tarefa.getId(), agora);
        } else {
            tarefaRepository.flush();
            hierarquia.recomputarDuracaoPaiPorId(parentId);
        }
    }

    @Transactional
    public TarefaResponse restaurar(UUID usuarioId, UUID id) {
        Tarefa tarefa = buscarDoUsuario(usuarioId, id);
        eventos.publishEvent(new TarefaAlteradaEvent(usuarioId));
        if (tarefa.getDeletedAt() == null) {
            throw new TarefaNaoEncontradaException();
        }
        Instant agora = clock.instant();
        tarefa.restore(agora);
        if (tarefa.getParentId() == null) {
            hierarquia.restaurarFilhosDeletados(tarefa.getId(), agora);
            hierarquia.recomputarDuracaoPai(tarefa);
        } else {
            hierarquia.restaurarPaiSeDeletado(tarefa.getParentId(), agora);
            tarefaRepository.flush();
            hierarquia.recomputarDuracaoPaiPorId(tarefa.getParentId());
        }
        return leitura.toResponse(
                usuarioId,
                tarefa,
                tagVinculoService.listarTagsTarefa(tarefa.getId()),
                objetivoVinculoService.listarObjetivosTarefa(tarefa.getId())
        );
    }

    @Transactional
    public void reordenar(UUID usuarioId, List<UUID> ids) {
        List<Tarefa> itens = carregarItensDoUsuario(ids, usuarioId);
        UUID parentId = itens.get(0).getParentId();
        boolean deletadas = itens.get(0).getDeletedAt() != null;
        for (Tarefa item : itens) {
            if (!Objects.equals(item.getParentId(), parentId)) {
                throw new ReordenacaoInvalidaException("Reordene apenas tarefas do mesmo nível.");
            }
            if ((item.getDeletedAt() != null) != deletadas) {
                throw new ReordenacaoInvalidaException("Não misture itens excluídos e ativos.");
            }
        }

        List<Tarefa> irmaos = tarefaRepository.findIrmaosOrdenados(usuarioId, parentId, deletadas);
        List<Tarefa> reordenados = Reordenacao.aplicar(irmaos, ids, Tarefa::getId);
        Instant agora = clock.instant();
        for (int i = 0; i < reordenados.size(); i++) {
            reordenados.get(i).definirOrdem(i, agora);
        }
        tarefaRepository.saveAll(reordenados);
    }

    private List<Tarefa> carregarItensDoUsuario(List<UUID> ids, UUID usuarioId) {
        List<Tarefa> itens = tarefaRepository.findAllById(ids);
        if (itens.size() != ids.size() || itens.stream().anyMatch(t -> !t.getUsuarioId().equals(usuarioId))) {
            throw new TarefaNaoEncontradaException();
        }
        return itens;
    }

    @Transactional
    public void processarAtrasos() {
        Instant agora = clock.instant();
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        Instant inicioDoDia = PeriodoBRT.intervaloDia(hoje).inicioInclusivo();
        tarefaRepository.atualizarStatusQuandoPrazoPassou(
                StatusTarefa.PENDENTE,
                StatusTarefa.ATRASADA,
                inicioDoDia,
                agora
        );
        tarefaRepository.atualizarStatusQuandoPrazoPassou(
                StatusTarefa.EM_PROGRESSO,
                StatusTarefa.ATRASADA,
                inicioDoDia,
                agora
        );
    }

    private Tarefa buscarDoUsuario(UUID usuarioId, UUID id) {
        return tarefaRepository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(TarefaNaoEncontradaException::new);
    }

    private static void validarCamposTexto(AtualizarTarefaRequest request) {
        if (request.titulo() != null && request.titulo().isBlank()) {
            throw new CampoTextoTarefaInvalidoException("Título não pode ser vazio.");
        }
    }
}
