package com.controlerotina.tarefa.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.execucao.dto.ResultadoConclusao;
import com.controlerotina.execucao.dto.ResultadoInicio;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.execucao.service.ExecucaoService;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.shared.exception.BlocoPlanoNaoEncontradoException;
import com.controlerotina.shared.exception.DuracaoSessaoInvalidaException;
import com.controlerotina.shared.exception.TarefaNaoElegivelException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class TarefaExecucaoAvulsaService {

    private final TarefaSlotAvulsoService slotAvulsoService;
    private final ExecucaoService execucaoService;
    private final PlanoRepository planoRepository;
    private final BlocoPlanoRepository blocoPlanoRepository;
    private final TarefaRepository tarefaRepository;
    private final ExecucaoRepository execucaoRepository;
    private final EsperaService esperaService;
    private final Clock clock;

    public TarefaExecucaoAvulsaService(
            TarefaSlotAvulsoService slotAvulsoService,
            ExecucaoService execucaoService,
            PlanoRepository planoRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            TarefaRepository tarefaRepository,
            ExecucaoRepository execucaoRepository,
            EsperaService esperaService,
            Clock clock
    ) {
        this.slotAvulsoService = slotAvulsoService;
        this.execucaoService = execucaoService;
        this.planoRepository = planoRepository;
        this.blocoPlanoRepository = blocoPlanoRepository;
        this.tarefaRepository = tarefaRepository;
        this.execucaoRepository = execucaoRepository;
        this.esperaService = esperaService;
        this.clock = clock;
    }

    @Transactional
    public ResultadoInicio iniciar(
            UUID usuarioId,
            UUID tarefaId,
            Integer duracaoMinutos,
            LocalDate data,
            UUID blocoId
    ) {
        LocalDate dia = data != null ? data : LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        garantirElegivelParaSessao(usuarioId, tarefaId);
        Optional<BlocoNoPlano> noPlano = buscarBlocoNoPlanoAberto(usuarioId, tarefaId, dia, blocoId);
        if (noPlano.isPresent()) {
            return execucaoService.iniciar(usuarioId, noPlano.get().bloco().getId());
        }
        int duracao = exigirDuracaoValida(usuarioId, tarefaId, duracaoMinutos);
        TarefaSlotAvulsoService.SlotAvulso slot =
                slotAvulsoService.materializar(usuarioId, tarefaId, dia, duracao);
        return execucaoService.iniciar(usuarioId, slot.bloco().getId());
    }

    /**
     * Conclusão manual: pode usar o bloco aberto do plano do dia (creditando a duração do bloco, não a pedida)
     * e lança exceção para tarefa com filhos, bloqueada ou sem restante. Por isso o webhook do GitHub não a
     * usa: precisa creditar exatamente o restante e não pode estourar exceção dentro da sua transação única.
     * Ver {@link #concluirRestante(UUID, UUID)}.
     */
    @Transactional
    public ResultadoConclusao concluirDireto(
            UUID usuarioId,
            UUID tarefaId,
            Integer duracaoMinutos,
            LocalDate data,
            UUID blocoId
    ) {
        LocalDate dia = data != null ? data : LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        garantirElegivelParaSessao(usuarioId, tarefaId);
        Optional<BlocoNoPlano> noPlano = buscarBlocoNoPlanoAberto(usuarioId, tarefaId, dia, blocoId);
        if (noPlano.isPresent()) {
            Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                    .orElseThrow(TarefaNaoEncontradaException::new);
            return execucaoService.concluirTarefaDiretoNoBloco(
                    usuarioId,
                    noPlano.get().bloco(),
                    tarefa
            );
        }
        int duracao = exigirDuracaoValida(usuarioId, tarefaId, duracaoMinutos);
        TarefaSlotAvulsoService.SlotAvulso slot =
                slotAvulsoService.materializar(usuarioId, tarefaId, dia, duracao);
        return execucaoService.concluirTarefaDiretoNoBloco(
                usuarioId,
                slot.bloco(),
                slot.tarefa()
        );
    }

    /**
     * Conclui creditando exatamente o restante da estimativa num slot avulso de hoje (BRT),
     * sem reusar bloco do plano. Vazio (sem exceção, para não marcar a transação do chamador
     * como rollback-only) quando a tarefa não existe, está encerrada, tem filhos, está
     * bloqueada por espera ou não tem restante.
     */
    @Transactional
    public Optional<ResultadoConclusao> concluirRestante(UUID usuarioId, UUID tarefaId) {
        Optional<Tarefa> encontrada = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                .filter(t -> t.getDeletedAt() == null
                        && t.getStatus() != StatusTarefa.FINALIZADA
                        && t.getStatus() != StatusTarefa.CANCELADA);
        if (encontrada.isEmpty()
                || tarefaRepository.existsByParentIdAndDeletedAtIsNull(tarefaId)
                || esperaService.tarefaBloqueada(usuarioId, encontrada.get())) {
            return Optional.empty();
        }
        int restante = slotAvulsoService.restanteMinutos(usuarioId, encontrada.get());
        if (restante <= 0) {
            return Optional.empty();
        }
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        TarefaSlotAvulsoService.SlotAvulso slot =
                slotAvulsoService.materializar(usuarioId, tarefaId, hoje, restante);
        return Optional.of(execucaoService.concluirTarefaDiretoNoBloco(usuarioId, slot.bloco(), slot.tarefa()));
    }

    /**
     * Folha e não bloqueada. Vale também quando a tarefa já tem bloco no plano aprovado,
     * caminho em que o slot avulso não é materializado.
     */
    private void garantirElegivelParaSessao(UUID usuarioId, UUID tarefaId) {
        if (tarefaRepository.existsByParentIdAndDeletedAtIsNull(tarefaId)) {
            throw new TarefaNaoElegivelException(tarefaId);
        }
        Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                .orElseThrow(TarefaNaoEncontradaException::new);
        esperaService.garantirTarefaNaoBloqueada(usuarioId, tarefa);
    }

    private int exigirDuracaoValida(UUID usuarioId, UUID tarefaId, Integer duracaoMinutos) {
        Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                .orElseThrow(TarefaNaoEncontradaException::new);
        if (tarefa.getDeletedAt() != null) {
            throw new TarefaNaoEncontradaException();
        }
        int restante = slotAvulsoService.restanteMinutos(usuarioId, tarefa);
        if (restante <= 0) {
            throw new TarefaNaoElegivelException(tarefaId);
        }
        if (duracaoMinutos == null || duracaoMinutos < 1 || duracaoMinutos > restante) {
            throw new DuracaoSessaoInvalidaException(restante);
        }
        return duracaoMinutos;
    }

    /**
     * Bloco do plano aprovado só é preferido se ainda não estiver {@code CONCLUIDO}.
     * {@code blocoId} opcional desambigua quando há mais de um bloco aberto da tarefa.
     */
    private Optional<BlocoNoPlano> buscarBlocoNoPlanoAberto(
            UUID usuarioId,
            UUID tarefaId,
            LocalDate dia,
            UUID blocoId
    ) {
        return planoRepository
                .findFirstByUsuarioIdAndDataAndStatusOrderByVersaoDesc(
                        usuarioId, dia, StatusPlano.APROVADO)
                .flatMap(plano -> resolverBlocoAberto(plano, tarefaId, blocoId));
    }

    private Optional<BlocoNoPlano> resolverBlocoAberto(Plano plano, UUID tarefaId, UUID blocoId) {
        if (blocoId != null) {
            BlocoPlano bloco = blocoPlanoRepository.findByIdAndPlanoId(blocoId, plano.getId())
                    .orElseThrow(BlocoPlanoNaoEncontradoException::new);
            if (bloco.getTarefaId() == null || !bloco.getTarefaId().equals(tarefaId)) {
                throw new BlocoPlanoNaoEncontradoException();
            }
            if (estaConcluido(bloco.getId())) {
                return Optional.empty();
            }
            return Optional.of(new BlocoNoPlano(plano, bloco));
        }

        List<BlocoPlano> blocos = blocoPlanoRepository
                .findByPlanoIdAndTarefaIdOrderByOrdemAsc(plano.getId(), tarefaId);
        for (BlocoPlano bloco : blocos) {
            if (!estaConcluido(bloco.getId())) {
                return Optional.of(new BlocoNoPlano(plano, bloco));
            }
        }
        return Optional.empty();
    }

    private boolean estaConcluido(UUID blocoId) {
        return execucaoRepository.findByBlocoPlanoId(blocoId)
                .map(Execucao::getStatus)
                .filter(status -> status == StatusExecucao.CONCLUIDO)
                .isPresent();
    }

    private record BlocoNoPlano(Plano plano, BlocoPlano bloco) {
    }
}
