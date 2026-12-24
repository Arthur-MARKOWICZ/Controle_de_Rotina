package com.controlerotina.execucao.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.execucao.dto.EstadoPausa;
import com.controlerotina.execucao.dto.ExecucaoResponse;
import com.controlerotina.execucao.dto.ExecucoesDoDiaResponse;
import com.controlerotina.execucao.dto.ItemExecucaoResponse;
import com.controlerotina.execucao.dto.ResultadoConclusao;
import com.controlerotina.execucao.dto.ResultadoInicio;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.ExecucaoPausa;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoPausaRepository;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.xp.dto.XpConclusaoResponse;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.habito.service.HabitoStreakService;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.BlocoPlanoNaoEncontradoException;
import com.controlerotina.shared.exception.ExecucaoBlocoConflitoException;
import com.controlerotina.shared.exception.ExecucaoJaConcluidaException;
import com.controlerotina.shared.exception.ExecucaoJaEmAndamentoException;
import com.controlerotina.shared.exception.ExecucaoJaPausadaException;
import com.controlerotina.shared.exception.ExecucaoNaoEmAndamentoException;
import com.controlerotina.shared.exception.ExecucaoNaoEncontradaException;
import com.controlerotina.shared.exception.ExecucaoNaoPausadaException;
import com.controlerotina.shared.exception.HabitoNaoEncontradoException;
import com.controlerotina.shared.exception.PlanoNaoExecutavelException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.tarefa.service.TarefaRecorrenciaService;
import com.controlerotina.xp.XpMotor;
import com.controlerotina.xp.service.XpConcessaoService;

@Service
public class ExecucaoService {

    private static final Set<StatusTarefa> STATUS_PARA_EM_PROGRESSO = Set.of(
            StatusTarefa.PENDENTE,
            StatusTarefa.ATRASADA
    );

    private final ExecucaoConsulta consulta;
    private final ExecucaoRepository execucaoRepository;
    private final ExecucaoPausaRepository pausaRepository;
    private final BlocoPlanoRepository blocoPlanoRepository;
    private final PlanoRepository planoRepository;
    private final TarefaRepository tarefaRepository;
    private final HabitoRepository habitoRepository;
    private final ProjetoRepository projetoRepository;
    private final XpConcessaoService xpConcessaoService;
    private final HabitoStreakService habitoStreakService;
    private final EsperaService esperaService;
    private final TarefaRecorrenciaService recorrenciaService;
    private final Clock clock;

    public ExecucaoService(
            ExecucaoRepository execucaoRepository,
            ExecucaoPausaRepository pausaRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            PlanoRepository planoRepository,
            TarefaRepository tarefaRepository,
            HabitoRepository habitoRepository,
            ProjetoRepository projetoRepository,
            XpConcessaoService xpConcessaoService,
            HabitoStreakService habitoStreakService,
            EsperaService esperaService,
            TarefaRecorrenciaService recorrenciaService,
            Clock clock
    ) {
        this.execucaoRepository = execucaoRepository;
        this.pausaRepository = pausaRepository;
        this.blocoPlanoRepository = blocoPlanoRepository;
        this.planoRepository = planoRepository;
        this.tarefaRepository = tarefaRepository;
        this.habitoRepository = habitoRepository;
        this.projetoRepository = projetoRepository;
        this.xpConcessaoService = xpConcessaoService;
        this.habitoStreakService = habitoStreakService;
        this.esperaService = esperaService;
        this.recorrenciaService = recorrenciaService;
        this.clock = clock;
        this.consulta = new ExecucaoConsulta(
                execucaoRepository, pausaRepository, blocoPlanoRepository, planoRepository, tarefaRepository,
                habitoRepository, projetoRepository, esperaService, clock);
    }

    @Transactional
    public ResultadoInicio iniciar(UUID usuarioId, UUID blocoId) {
        return iniciar(usuarioId, blocoId, false);
    }

    /**
     * Igual a {@link #iniciar(UUID, UUID)}, mas devolve a execução existente (não criada)
     * quando o bloco já está {@code EM_ANDAMENTO}, em vez de 409.
     */
    @Transactional
    public ResultadoInicio iniciarOuRetomar(UUID usuarioId, UUID blocoId) {
        return iniciar(usuarioId, blocoId, true);
    }

    private ResultadoInicio iniciar(UUID usuarioId, UUID blocoId, boolean retomarEmAndamento) {
        BlocoPlano bloco = carregarBlocoDoUsuario(usuarioId, blocoId);
        garantirPlanoExecutavel(bloco, usuarioId);

        Instant agora = clock.instant();
        var existente = execucaoRepository.findByBlocoPlanoId(bloco.getId());

        if (existente.isEmpty()) {
            try {
                Execucao criada = execucaoRepository.saveAndFlush(Execucao.iniciarNova(
                        UUID.randomUUID(),
                        usuarioId,
                        bloco.getId(),
                        agora
                ));
                marcarTarefaEmProgressoSeAplicavel(bloco, usuarioId, agora);
                return new ResultadoInicio(criada, true);
            } catch (DataIntegrityViolationException ex) {
                if (violaUniqueExecucaoBloco(ex)) {
                    throw new ExecucaoBlocoConflitoException();
                }
                throw ex;
            }
        }

        Execucao execucao = existente.get();
        return switch (execucao.getStatus()) {
            case EM_ANDAMENTO -> {
                if (!retomarEmAndamento) {
                    throw new ExecucaoJaEmAndamentoException();
                }
                yield new ResultadoInicio(execucao, false);
            }
            case CONCLUIDO -> throw new ExecucaoJaConcluidaException();
            case ABORTADO, NAO_INICIADO -> {
                execucao.reiniciar(agora);
                Execucao salva = execucaoRepository.save(execucao);
                marcarTarefaEmProgressoSeAplicavel(bloco, usuarioId, agora);
                yield new ResultadoInicio(salva, false);
            }
        };
    }

    private static boolean violaUniqueExecucaoBloco(DataIntegrityViolationException ex) {
        String mensagem = mensagemCompleta(ex).toLowerCase();
        return mensagem.contains("uk_execucao_bloco_plano");
    }

    private static String mensagemCompleta(Throwable ex) {
        StringBuilder sb = new StringBuilder();
        Throwable atual = ex;
        while (atual != null) {
            if (atual.getMessage() != null) {
                sb.append(' ').append(atual.getMessage());
            }
            atual = atual.getCause();
        }
        return sb.toString();
    }

    @Transactional
    public Execucao abortar(UUID usuarioId, UUID execucaoId) {
        Execucao execucao = carregarExecucaoDoUsuario(usuarioId, execucaoId);
        BlocoPlano bloco = carregarBlocoDoUsuario(usuarioId, execucao.getBlocoPlanoId());
        garantirPlanoExecutavel(bloco, usuarioId);

        if (execucao.getStatus() != StatusExecucao.EM_ANDAMENTO) {
            throw new ExecucaoNaoEmAndamentoException();
        }

        Instant agora = clock.instant();
        fecharPausaAberta(execucao, agora);
        execucao.abortar(agora);
        return execucaoRepository.save(execucao);
    }

    @Transactional
    public Execucao pausar(UUID usuarioId, UUID execucaoId) {
        Execucao execucao = carregarExecucaoDoUsuario(usuarioId, execucaoId);
        BlocoPlano bloco = carregarBlocoDoUsuario(usuarioId, execucao.getBlocoPlanoId());
        garantirPlanoExecutavel(bloco, usuarioId);
        if (execucao.getStatus() != StatusExecucao.EM_ANDAMENTO) {
            throw new ExecucaoNaoEmAndamentoException();
        }
        if (pausaAbertaDaTentativa(execucao).isPresent()) {
            throw new ExecucaoJaPausadaException();
        }
        Instant agora = clock.instant();
        try {
            pausaRepository.saveAndFlush(ExecucaoPausa.abrir(
                    UUID.randomUUID(), execucao.getId(), usuarioId, agora));
        } catch (DataIntegrityViolationException ex) {
            throw new ExecucaoJaPausadaException();
        }
        return execucao;
    }

    @Transactional
    public Execucao retomar(UUID usuarioId, UUID execucaoId) {
        Execucao execucao = carregarExecucaoDoUsuario(usuarioId, execucaoId);
        BlocoPlano bloco = carregarBlocoDoUsuario(usuarioId, execucao.getBlocoPlanoId());
        garantirPlanoExecutavel(bloco, usuarioId);
        if (execucao.getStatus() != StatusExecucao.EM_ANDAMENTO) {
            throw new ExecucaoNaoEmAndamentoException();
        }
        ExecucaoPausa pausa = pausaAbertaDaTentativa(execucao)
                .orElseThrow(ExecucaoNaoPausadaException::new);
        pausa.encerrar(clock.instant());
        pausaRepository.save(pausa);
        return execucao;
    }

    @Transactional(readOnly = true)
    public ExecucaoResponse paraResposta(Execucao execucao) {
        return paraResposta(execucao, null);
    }

    @Transactional(readOnly = true)
    public ExecucaoResponse paraResposta(Execucao execucao, XpConclusaoResponse xp) {
        EstadoPausa pausa = consulta.estadoPausa(execucao);
        return ExecucaoResponse.from(execucao, xp, pausa);
    }

    @Transactional
    public ResultadoConclusao concluir(UUID usuarioId, UUID execucaoId) {
        Execucao execucao = carregarExecucaoDoUsuario(usuarioId, execucaoId);
        BlocoPlano bloco = carregarBlocoDoUsuario(usuarioId, execucao.getBlocoPlanoId());
        Plano plano = garantirPlanoExecutavel(bloco, usuarioId);

        if (execucao.getStatus() != StatusExecucao.EM_ANDAMENTO) {
            throw new ExecucaoNaoEmAndamentoException();
        }

        Instant agora = clock.instant();
        fecharPausaAberta(execucao, agora);
        int minutosEfetivos = XpMotor.minutosEfetivos(
                bloco.getDuracaoMinutos(),
                execucao.getIniciadoEm(),
                agora,
                consulta.segundosPausaAposFechar(execucao, agora)
        );

        if (bloco.getHabitoId() != null) {
            return concluirBlocoHabito(usuarioId, bloco, plano, execucao, minutosEfetivos, agora);
        }

        execucao.concluir(agora);
        execucaoRepository.save(execucao);

        Tarefa tarefa = atualizarTarefaAposConcluir(bloco.getTarefaId(), usuarioId, agora);
        int somaEfetivosTarefa = consulta.somarMinutosEfetivosConcluidos(bloco.getTarefaId(), usuarioId);
        XpConcessaoService.ResultadoConcessao xp = xpConcessaoService.concederAoConcluir(
                usuarioId,
                execucao.getId(),
                minutosEfetivos,
                somaEfetivosTarefa,
                tarefa
        );
        return new ResultadoConclusao(execucao, xp);
    }

    /**
     * Conclui execução de tarefa já materializada (avulso ou plano), inclusive direto
     * sem passar por EM_ANDAMENTO. XP/tempo efetivo = duração planejada do bloco.
     */
    @Transactional
    public ResultadoConclusao concluirTarefaDiretoNoBloco(
            UUID usuarioId,
            BlocoPlano bloco,
            Tarefa tarefa
    ) {
        if (bloco.getTarefaId() == null || !bloco.getTarefaId().equals(tarefa.getId())) {
            throw new PlanoNaoExecutavelException();
        }
        garantirPlanoExecutavel(bloco, usuarioId);

        Instant agora = clock.instant();
        var existente = execucaoRepository.findByBlocoPlanoId(bloco.getId());

        if (existente.isPresent()) {
            Execucao execucao = existente.get();
            return switch (execucao.getStatus()) {
                case CONCLUIDO -> throw new ExecucaoJaConcluidaException();
                case EM_ANDAMENTO -> {
                    fecharPausaAberta(execucao, agora);
                    int minutosEfetivos = XpMotor.minutosEfetivos(
                            bloco.getDuracaoMinutos(),
                            execucao.getIniciadoEm(),
                            agora,
                            consulta.segundosPausaAposFechar(execucao, agora)
                    );
                    yield finalizarTarefaAposConclusao(
                            usuarioId, bloco, execucao, minutosEfetivos, agora, false);
                }
                case ABORTADO, NAO_INICIADO -> {
                    execucao.concluirDireto(agora);
                    Execucao salva = execucaoRepository.save(execucao);
                    yield finalizarTarefaAposConclusao(
                            usuarioId, bloco, salva, bloco.getDuracaoMinutos(), agora, true);
                }
            };
        }

        try {
            Execucao criada = execucaoRepository.saveAndFlush(Execucao.concluirDiretoNova(
                    UUID.randomUUID(),
                    usuarioId,
                    bloco.getId(),
                    agora
            ));
            return finalizarTarefaAposConclusao(
                    usuarioId, bloco, criada, bloco.getDuracaoMinutos(), agora, true);
        } catch (DataIntegrityViolationException ex) {
            if (violaUniqueExecucaoBloco(ex)) {
                throw new ExecucaoBlocoConflitoException();
            }
            throw ex;
        }
    }

    private ResultadoConclusao finalizarTarefaAposConclusao(
            UUID usuarioId,
            BlocoPlano bloco,
            Execucao execucao,
            int minutosEfetivos,
            Instant agora,
            boolean creditoDireto
    ) {
        if (!creditoDireto) {
            execucao.concluir(agora);
            execucaoRepository.save(execucao);
        }

        Tarefa tarefa = atualizarTarefaAposConcluir(bloco.getTarefaId(), usuarioId, agora);
        // Crédito direto: timestamps iguais → soma pela duração planejada dos blocos.
        // Timer: mantém minutos efetivos do intervalo.
        int somaEfetivosTarefa = creditoDireto
                ? (int) execucaoRepository.somarDuracaoMinutosPorTarefaEStatus(
                        bloco.getTarefaId(), usuarioId, StatusExecucao.CONCLUIDO)
                : consulta.somarMinutosEfetivosConcluidos(bloco.getTarefaId(), usuarioId);
        XpConcessaoService.ResultadoConcessao xp = xpConcessaoService.concederAoConcluir(
                usuarioId,
                execucao.getId(),
                minutosEfetivos,
                somaEfetivosTarefa,
                tarefa
        );
        return new ResultadoConclusao(execucao, xp);
    }

    /**
     * Conclui execução de hábito já materializada (avulso ou plano), inclusive direto
     * sem passar por EM_ANDAMENTO. Sem {@code minutosInformados}, usa a duração do bloco;
     * com execução {@code EM_ANDAMENTO}, vale o timer e os minutos são ignorados.
     */
    @Transactional
    public ResultadoConclusao concluirHabitoDiretoNoBloco(
            UUID usuarioId,
            BlocoPlano bloco,
            Plano plano,
            Habito habito,
            Integer minutosInformados
    ) {
        if (bloco.getHabitoId() == null || !bloco.getHabitoId().equals(habito.getId())) {
            throw new PlanoNaoExecutavelException();
        }
        Instant agora = clock.instant();
        int minutos = minutosInformados != null ? minutosInformados : bloco.getDuracaoMinutos();
        var existente = execucaoRepository.findByBlocoPlanoId(bloco.getId());

        if (existente.isPresent()) {
            Execucao execucao = existente.get();
            return switch (execucao.getStatus()) {
                case CONCLUIDO -> throw new ExecucaoJaConcluidaException();
                case EM_ANDAMENTO -> {
                    fecharPausaAberta(execucao, agora);
                    int minutosEfetivos = XpMotor.minutosEfetivos(
                            bloco.getDuracaoMinutos(),
                            execucao.getIniciadoEm(),
                            agora,
                            consulta.segundosPausaAposFechar(execucao, agora)
                    );
                    yield concluirBlocoHabito(usuarioId, bloco, plano, execucao, minutosEfetivos, agora);
                }
                case ABORTADO, NAO_INICIADO -> {
                    boolean jaCumprido = execucaoRepository.existsCumprimentoHabitoNaData(
                            habito.getId(), plano.getData(), StatusExecucao.CONCLUIDO);
                    execucao.concluirDireto(agora, minutos);
                    Execucao salva = execucaoRepository.save(execucao);
                    yield finalizarHabitoAposConclusao(
                            usuarioId, habito, plano.getData(), salva, bloco.getDuracaoMinutos(), jaCumprido);
                }
            };
        }

        boolean jaCumprido = execucaoRepository.existsCumprimentoHabitoNaData(
                habito.getId(), plano.getData(), StatusExecucao.CONCLUIDO);
        try {
            Execucao criada = execucaoRepository.saveAndFlush(Execucao.concluirDiretoNova(
                    UUID.randomUUID(),
                    usuarioId,
                    bloco.getId(),
                    agora,
                    minutos
            ));
            return finalizarHabitoAposConclusao(
                    usuarioId, habito, plano.getData(), criada, bloco.getDuracaoMinutos(), jaCumprido);
        } catch (DataIntegrityViolationException ex) {
            if (violaUniqueExecucaoBloco(ex)) {
                throw new ExecucaoBlocoConflitoException();
            }
            throw ex;
        }
    }

    private ResultadoConclusao concluirBlocoHabito(
            UUID usuarioId,
            BlocoPlano bloco,
            Plano plano,
            Execucao execucao,
            int minutosEfetivos,
            Instant agora
    ) {
        boolean jaCumprido = execucaoRepository.existsCumprimentoHabitoNaData(
                bloco.getHabitoId(), plano.getData(), StatusExecucao.CONCLUIDO);
        execucao.concluir(agora);
        execucaoRepository.save(execucao);

        Habito habito = habitoRepository.findByIdAndUsuarioId(bloco.getHabitoId(), usuarioId)
                .orElseThrow(HabitoNaoEncontradoException::new);
        habitoStreakService.registrarCumprimento(habito, plano.getData(), jaCumprido);

        XpConcessaoService.ResultadoConcessao xp = xpConcessaoService.concederBlocoHabito(
                usuarioId,
                execucao.getId(),
                minutosEfetivos
        );
        return new ResultadoConclusao(execucao, xp);
    }

    private ResultadoConclusao finalizarHabitoAposConclusao(
            UUID usuarioId,
            Habito habito,
            LocalDate dataPlano,
            Execucao execucao,
            int duracaoMinutos,
            boolean jaCumpridoAntes
    ) {
        habitoStreakService.registrarCumprimento(habito, dataPlano, jaCumpridoAntes);

        int minutosEfetivos = execucao.getMinutosInformados() != null
                ? XpMotor.minutosEfetivos(duracaoMinutos, execucao.getMinutosInformados())
                : XpMotor.minutosEfetivos(duracaoMinutos, execucao.getIniciadoEm(), execucao.getConcluidoEm());
        XpConcessaoService.ResultadoConcessao xp = xpConcessaoService.concederBlocoHabito(
                usuarioId,
                execucao.getId(),
                minutosEfetivos
        );
        return new ResultadoConclusao(execucao, xp);
    }

    @Transactional(readOnly = true)
    public ExecucoesDoDiaResponse listar(UUID usuarioId, LocalDate data) {
        return consulta.listar(usuarioId, data);
    }

    @Transactional(readOnly = true)
    public Optional<ItemExecucaoResponse> buscarAtiva(UUID usuarioId) {
        return consulta.buscarAtiva(usuarioId);
    }

    private Tarefa atualizarTarefaAposConcluir(UUID tarefaId, UUID usuarioId, Instant agora) {
        Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                .orElseThrow(TarefaNaoEncontradaException::new);

        StatusTarefa statusAntes = tarefa.getStatus();
        if (STATUS_PARA_EM_PROGRESSO.contains(tarefa.getStatus())) {
            tarefa.atualizar(null, null, null, null, StatusTarefa.EM_PROGRESSO, null, agora);
        }

        long minutosConcluidos = execucaoRepository.somarDuracaoMinutosPorTarefaEStatus(
                tarefaId,
                usuarioId,
                StatusExecucao.CONCLUIDO
        );
        int minutosNecessarios = tarefa.getDuracaoMinutos();

        if (minutosConcluidos >= minutosNecessarios) {
            tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, agora);
        }

        Tarefa salva = tarefaRepository.save(tarefa);
        if (statusAntes != StatusTarefa.FINALIZADA && salva.getStatus() == StatusTarefa.FINALIZADA) {
            recorrenciaService.gerarProxima(salva);
        }
        if (salva.getStatus() == StatusTarefa.FINALIZADA && salva.getParentId() != null) {
            finalizarPaiSeTodosFilhosFinalizados(salva.getParentId(), agora);
        }
        return salva;
    }

    private void finalizarPaiSeTodosFilhosFinalizados(UUID parentId, Instant agora) {
        if (tarefaRepository.existsByParentIdAndDeletedAtIsNullAndStatusNot(
                parentId, StatusTarefa.FINALIZADA)) {
            return;
        }
        Tarefa pai = tarefaRepository.findById(parentId).orElse(null);
        if (pai == null || pai.getDeletedAt() != null || pai.getStatus() == StatusTarefa.FINALIZADA) {
            return;
        }
        pai.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, agora);
        tarefaRepository.save(pai);
        recorrenciaService.gerarProxima(pai);
    }

    private void marcarTarefaEmProgressoSeAplicavel(BlocoPlano bloco, UUID usuarioId, Instant agora) {
        if (bloco.getTarefaId() == null) {
            return;
        }
        Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(bloco.getTarefaId(), usuarioId)
                .orElseThrow(TarefaNaoEncontradaException::new);

        if (!STATUS_PARA_EM_PROGRESSO.contains(tarefa.getStatus())) {
            return;
        }

        tarefa.atualizar(null, null, null, null, StatusTarefa.EM_PROGRESSO, null, agora);
        tarefaRepository.save(tarefa);
    }

    private BlocoPlano carregarBlocoDoUsuario(UUID usuarioId, UUID blocoId) {
        BlocoPlano bloco = blocoPlanoRepository.findById(blocoId)
                .orElseThrow(BlocoPlanoNaoEncontradoException::new);
        planoRepository.findByIdAndUsuarioId(bloco.getPlanoId(), usuarioId)
                .orElseThrow(BlocoPlanoNaoEncontradoException::new);
        return bloco;
    }

    private Execucao carregarExecucaoDoUsuario(UUID usuarioId, UUID execucaoId) {
        return execucaoRepository.findByIdAndUsuarioId(execucaoId, usuarioId)
                .orElseThrow(ExecucaoNaoEncontradaException::new);
    }

    private Optional<ExecucaoPausa> pausaAbertaDaTentativa(Execucao execucao) {
        return pausaRepository.findByExecucaoIdAndEncerradoEmIsNull(execucao.getId())
                .filter(pausa -> ExecucaoPausaCalculo.daTentativaAtual(pausa, execucao.getIniciadoEm()));
    }

    private void fecharPausaAberta(Execucao execucao, Instant agora) {
        pausaAbertaDaTentativa(execucao).ifPresent(pausa -> {
            pausa.encerrar(agora);
            pausaRepository.save(pausa);
        });
    }

    private Plano garantirPlanoExecutavel(BlocoPlano bloco, UUID usuarioId) {
        Plano plano = planoRepository.findByIdAndUsuarioId(bloco.getPlanoId(), usuarioId)
                .orElseThrow(BlocoPlanoNaoEncontradoException::new);
        if (!consulta.planoExecutavel(bloco, plano)) {
            throw new PlanoNaoExecutavelException();
        }
        return plano;
    }
}
