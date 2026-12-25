package com.controlerotina.planner.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.controlerotina.capacidade.dto.CapacidadeResolvidaResponse;
import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.capacidade.entity.JanelaHorario;
import com.controlerotina.capacidade.repository.JanelaHorarioRepository;
import com.controlerotina.capacidade.service.CapacidadeResolvidaService;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.motor.MotorAlocacao;
import com.controlerotina.planner.motor.ResultadoAlocacao;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.projeto.entity.ReservaProjetoSemanal;
import com.controlerotina.projeto.repository.ReservaProjetoSemanalRepository;
import com.controlerotina.shared.exception.PlanoJaAprovadoException;
import com.controlerotina.shared.exception.PlanoVersaoConflitoException;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class PlannerGeracaoService {

    private static final List<StatusTarefa> STATUS_ELEGIVEIS = List.of(
            StatusTarefa.PENDENTE,
            StatusTarefa.EM_PROGRESSO,
            StatusTarefa.ATRASADA
    );

    private final CapacidadeResolvidaService capacidadeResolvidaService;
    private final TarefaRepository tarefaRepository;
    private final HabitoRepository habitoRepository;
    private final PlanoRepository planoRepository;
    private final BlocoPlanoRepository blocoPlanoRepository;
    private final ExecucaoRepository execucaoRepository;
    private final ReservaProjetoSemanalRepository reservaProjetoSemanalRepository;
    private final EsperaService esperaService;
    private final JanelaHorarioRepository janelaHorarioRepository;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public PlannerGeracaoService(
            CapacidadeResolvidaService capacidadeResolvidaService,
            TarefaRepository tarefaRepository,
            HabitoRepository habitoRepository,
            PlanoRepository planoRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            ExecucaoRepository execucaoRepository,
            ReservaProjetoSemanalRepository reservaProjetoSemanalRepository,
            EsperaService esperaService,
            JanelaHorarioRepository janelaHorarioRepository,
            Clock clock,
            PlatformTransactionManager transactionManager
    ) {
        this.capacidadeResolvidaService = capacidadeResolvidaService;
        this.tarefaRepository = tarefaRepository;
        this.habitoRepository = habitoRepository;
        this.planoRepository = planoRepository;
        this.blocoPlanoRepository = blocoPlanoRepository;
        this.execucaoRepository = execucaoRepository;
        this.reservaProjetoSemanalRepository = reservaProjetoSemanalRepository;
        this.esperaService = esperaService;
        this.janelaHorarioRepository = janelaHorarioRepository;
        this.clock = clock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Gera a janela multi-dia a partir de {@code inicio} e devolve o plano do dia {@code inicio}.
     * Estratégia sob corrida em {@code uk_plano_usuario_data_versao}:
     * retry controlado <strong>uma</strong> vez; se ainda conflitar → 409.
     */
    public Plano gerar(UUID usuarioId, LocalDate inicio) {
        return gerarComRetry(usuarioId, inicio, false);
    }

    /**
     * Gera rascunhos de proposta mesmo quando já há plano {@code APROVADO} nos dias da janela.
     * Não altera planos aprovados existentes.
     */
    public Plano gerarProposta(UUID usuarioId, LocalDate inicio) {
        return gerarComRetry(usuarioId, inicio, true);
    }

    private Plano gerarComRetry(UUID usuarioId, LocalDate inicio, boolean comoProposta) {
        try {
            return exigirPlano(transactionTemplate.execute(
                    status -> gerarJanelaNaTransacao(usuarioId, inicio, comoProposta)));
        } catch (DataIntegrityViolationException ex) {
            if (!violaUniqueVersao(ex)) {
                throw ex;
            }
            try {
                return exigirPlano(transactionTemplate.execute(
                        status -> gerarJanelaNaTransacao(usuarioId, inicio, comoProposta)));
            } catch (DataIntegrityViolationException retryEx) {
                if (violaUniqueVersao(retryEx)) {
                    throw new PlanoVersaoConflitoException();
                }
                throw retryEx;
            }
        }
    }

    private static Plano exigirPlano(Plano plano) {
        if (plano == null) {
            throw new IllegalStateException("Geração de plano não retornou resultado.");
        }
        return plano;
    }

    private Plano gerarJanelaNaTransacao(UUID usuarioId, LocalDate inicio, boolean comoProposta) {
        boolean inicioAprovado = planoRepository.existsByUsuarioIdAndDataAndStatus(
                usuarioId, inicio, StatusPlano.APROVADO);
        if (inicioAprovado && !comoProposta) {
            throw new PlanoJaAprovadoException(inicio);
        }

        List<Tarefa> candidatas = tarefaRepository.findByUsuarioIdAndDeletedAtIsNullAndStatusIn(
                usuarioId,
                STATUS_ELEGIVEIS
        );
        Set<UUID> paisComFilhos = idsComFilhosNaoDeletados(candidatas);
        Set<UUID> bloqueadas = esperaService.idsTarefasBloqueadas(usuarioId, candidatas);
        Map<UUID, Integer> saldoPorTarefa = new HashMap<>();
        List<Tarefa> elegiveis = new ArrayList<>();
        for (Tarefa tarefa : candidatas) {
            if (paisComFilhos.contains(tarefa.getId())) {
                continue;
            }
            if (bloqueadas.contains(tarefa.getId())) {
                continue;
            }
            long minutosConcluidos = execucaoRepository.somarDuracaoMinutosPorTarefaEStatus(
                    tarefa.getId(),
                    usuarioId,
                    StatusExecucao.CONCLUIDO
            );
            int saldo = MotorAlocacao.calcularSaldoMinutos(tarefa.getDuracaoMinutos(), minutosConcluidos);
            if (saldo > 0) {
                elegiveis.add(tarefa);
                saldoPorTarefa.put(tarefa.getId(), saldo);
            }
        }

        // Hábito por quantidade (METRICA) não tem duração: fica fora do plano e da capacidade.
        List<Habito> habitosAtivos = habitoRepository.findByUsuarioIdAndStatusAndDeletedAtIsNull(
                usuarioId, StatusHabito.ATIVO).stream().filter(h -> !h.isMetrica()).toList();

        LocalDate fim = MotorAlocacao.fimJanela(inicio, elegiveis);
        List<CapacidadeResolvidaResponse> capacidades = capacidadeResolvidaService
                .resolver(usuarioId, inicio, fim);

        Map<DiaSemana, List<MotorAlocacao.ReservaPedido>> reservasPorDiaSemana =
                reservaProjetoSemanalRepository.findByUsuarioId(usuarioId).stream()
                        .filter(r -> r.getMinutosReservados() > 0)
                        .collect(Collectors.groupingBy(
                                ReservaProjetoSemanal::getDiaSemana,
                                Collectors.mapping(
                                        r -> new MotorAlocacao.ReservaPedido(
                                                r.getProjetoId(),
                                                r.getMinutosReservados()
                                        ),
                                        Collectors.toList()
                                )
                        ));

        List<MotorAlocacao.DiaCapacidade> dias = capacidades.stream()
                .map(c -> new MotorAlocacao.DiaCapacidade(
                        c.data(),
                        c.minutosDisponiveis(),
                        reservasPorDiaSemana.getOrDefault(DiaSemana.de(c.data()), List.of())
                ))
                .toList();

        Map<LocalDate, ResultadoAlocacao> alocacaoPorDia = MotorAlocacao.alocarJanela(
                elegiveis,
                saldoPorTarefa,
                dias,
                habitosAtivos
        );

        List<JanelaHorario> janelas = janelaHorarioRepository.findByUsuarioId(usuarioId);
        Instant agora = clock.instant();
        UUID propostaId = UUID.randomUUID();
        Plano planoInicio = null;

        for (MotorAlocacao.DiaCapacidade dia : dias) {
            boolean diaAprovado = planoRepository.existsByUsuarioIdAndDataAndStatus(
                    usuarioId, dia.data(), StatusPlano.APROVADO);
            if (diaAprovado && !comoProposta) {
                continue;
            }

            ResultadoAlocacao alocacao = alocacaoPorDia.getOrDefault(
                    dia.data(),
                    new ResultadoAlocacao(List.of(), false, MotorAlocacao.MENSAGEM_SEM_TEMPO)
            );

            int proximaVersao = planoRepository.findMaxVersaoByUsuarioIdAndData(usuarioId, dia.data()) + 1;
            Plano plano = planoRepository.saveAndFlush(new Plano(
                    UUID.randomUUID(),
                    usuarioId,
                    dia.data(),
                    proximaVersao,
                    StatusPlano.RASCUNHO,
                    alocacao.temConflito(),
                    alocacao.mensagem(),
                    propostaId,
                    alocacao.itensNaoAlocados(),
                    agora,
                    agora,
                    agora
            ));

            UUID planoId = plano.getId();
            List<BlocoPlano> concluidos = diaAprovado
                    ? BlocosNasJanelas.concluidos(
                            planoRepository, blocoPlanoRepository, execucaoRepository, usuarioId, dia.data())
                    : List.of();
            List<BlocoPlano> blocos = alocacao.blocos().stream()
                    .map(bloco -> {
                        BlocoPlano novo = new BlocoPlano(
                                UUID.randomUUID(),
                                planoId,
                                bloco.tarefaId(),
                                bloco.habitoId(),
                                bloco.duracaoMinutos(),
                                bloco.ordem(),
                                agora,
                                agora
                        );
                        novo.registrarMotivo(bloco.motivo());
                        return novo;
                    })
                    .toList();
            BlocosNasJanelas.posicionar(
                    BlocosNasJanelas.janelasDoDia(janelas, dia.data()),
                    BlocosNasJanelas.ocupados(concluidos),
                    blocos.stream().filter(b -> !BlocosNasJanelas.repete(b, concluidos)).toList()
            );
            blocoPlanoRepository.saveAll(blocos);

            if (dia.data().equals(inicio)) {
                planoInicio = plano;
            }
        }

        if (planoInicio == null) {
            throw new PlanoJaAprovadoException(inicio);
        }
        return planoInicio;
    }

    private Set<UUID> idsComFilhosNaoDeletados(List<Tarefa> candidatas) {
        if (candidatas.isEmpty()) {
            return Set.of();
        }
        return tarefaRepository.findParentIdsComFilhosNaoDeletados(
                candidatas.stream().map(Tarefa::getId).toList()
        );
    }

    private static boolean violaUniqueVersao(DataIntegrityViolationException ex) {
        String mensagem = mensagemCompleta(ex).toLowerCase();
        return mensagem.contains("uk_plano_usuario_data_versao");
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
}
