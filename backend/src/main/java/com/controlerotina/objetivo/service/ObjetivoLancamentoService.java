package com.controlerotina.objetivo.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.objetivo.dto.AtualizarLancamentoRequest;
import com.controlerotina.objetivo.dto.CriarLancamentoRequest;
import com.controlerotina.objetivo.dto.LancamentoResponse;
import com.controlerotina.objetivo.entity.Objetivo;
import com.controlerotina.objetivo.entity.ObjetivoLancamento;
import com.controlerotina.objetivo.entity.StatusObjetivo;
import com.controlerotina.objetivo.repository.ObjetivoLancamentoRepository;
import com.controlerotina.objetivo.repository.ObjetivoRepository;
import com.controlerotina.shared.exception.AlvoSomadoPorHabitoException;
import com.controlerotina.shared.exception.DataLancamentoInvalidaException;
import com.controlerotina.shared.exception.LancamentoJaExisteException;
import com.controlerotina.shared.exception.LancamentoNaoEncontradoException;
import com.controlerotina.shared.exception.MetaSemAlvoException;
import com.controlerotina.shared.exception.ObjetivoNaoAtivoException;
import com.controlerotina.shared.exception.ObjetivoNaoEncontradoException;
import com.controlerotina.shared.exception.ValorLancamentoInvalidoException;

import jakarta.persistence.EntityManager;

/**
 * Lançamentos de avanço. Toda escrita trava a linha da meta, o que serializa requisições iguais e a
 * corrida com o encerramento.
 */
@Service
public class ObjetivoLancamentoService {

    private static final Sort MAIS_RECENTE_PRIMEIRO =
            Sort.by(Sort.Order.desc("data"), Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final ObjetivoRepository objetivoRepository;
    private final ObjetivoLancamentoRepository lancamentoRepository;
    private final EntityManager entityManager;
    private final Clock clock;

    public ObjetivoLancamentoService(
            ObjetivoRepository objetivoRepository,
            ObjetivoLancamentoRepository lancamentoRepository,
            EntityManager entityManager,
            Clock clock
    ) {
        this.objetivoRepository = objetivoRepository;
        this.lancamentoRepository = lancamentoRepository;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /** {@code criado} falso: repetição, devolve o que já está gravado sem alterar. */
    public record Criacao(LancamentoResponse lancamento, boolean criado) {
    }

    @Transactional(readOnly = true)
    public Page<LancamentoResponse> listar(UUID usuarioId, UUID objetivoId, int pagina, int tamanho) {
        Objetivo objetivo = objetivoRepository.findByIdAndUsuarioId(objetivoId, usuarioId)
                .orElseThrow(ObjetivoNaoEncontradoException::new);
        return lancamentoRepository
                .findByObjetivoId(objetivoId, PageRequest.of(pagina, tamanho, MAIS_RECENTE_PRIMEIRO))
                .map(lancamento -> resposta(objetivo, lancamento));
    }

    @Transactional
    public Criacao criar(UUID usuarioId, UUID objetivoId, CriarLancamentoRequest request) {
        Objetivo objetivo = travar(usuarioId, objetivoId);
        // Sem filtrar por usuário: um id de outra conta nunca pode ser sobrescrito.
        ObjetivoLancamento existente = lancamentoRepository.findById(request.id()).orElse(null);
        if (existente != null) {
            if (!existente.getObjetivoId().equals(objetivoId)) {
                throw new LancamentoJaExisteException();
            }
            return new Criacao(resposta(objetivo, existente), false);
        }
        exigirAlvoAtivo(objetivo);
        int valor = validarValor(request.valor());
        ObjetivoLancamento novo = new ObjetivoLancamento(
                request.id(), usuarioId, objetivoId, validarData(objetivo, request.data()), valor, clock.instant());
        // persist, nunca save: com o id preenchido o save faria merge.
        entityManager.persist(novo);
        return new Criacao(resposta(objetivo, novo), true);
    }

    @Transactional
    public LancamentoResponse corrigir(
            UUID usuarioId,
            UUID objetivoId,
            UUID id,
            AtualizarLancamentoRequest request
    ) {
        Objetivo objetivo = travar(usuarioId, objetivoId);
        exigirAlvoAtivo(objetivo);
        ObjetivoLancamento lancamento = buscar(objetivoId, id);
        int valor = request.valor() == null ? lancamento.getValor() : validarValor(request.valor());
        LocalDate data = request.data() == null ? lancamento.getData() : validarData(objetivo, request.data());
        lancamento.corrigir(data, valor, clock.instant());
        return resposta(objetivo, lancamento);
    }

    @Transactional
    public void remover(UUID usuarioId, UUID objetivoId, UUID id) {
        exigirAlvoAtivo(travar(usuarioId, objetivoId));
        lancamentoRepository.delete(buscar(objetivoId, id));
    }

    private Objetivo travar(UUID usuarioId, UUID objetivoId) {
        return objetivoRepository.travar(objetivoId, usuarioId).orElseThrow(ObjetivoNaoEncontradoException::new);
    }

    private ObjetivoLancamento buscar(UUID objetivoId, UUID id) {
        return lancamentoRepository.findByIdAndObjetivoId(id, objetivoId)
                .orElseThrow(LancamentoNaoEncontradoException::new);
    }

    private static void exigirAlvoAtivo(Objetivo objetivo) {
        if (objetivo.getStatus() != StatusObjetivo.ATIVO) {
            throw new ObjetivoNaoAtivoException("Reabra a meta para mexer nos lançamentos.");
        }
        if (objetivo.getAlvoValor() == null) {
            throw new MetaSemAlvoException();
        }
        if (objetivo.getAlvoHabitoId() != null) {
            throw new AlvoSomadoPorHabitoException();
        }
    }

    private static int validarValor(@Nullable Integer valor) {
        if (valor == null || valor < 1 || valor > Objetivo.ALVO_VALOR_MAXIMO) {
            throw new ValorLancamentoInvalidoException();
        }
        return valor;
    }

    private LocalDate validarData(Objetivo objetivo, @Nullable LocalDate data) {
        if (data == null
                || data.isAfter(hoje())
                || (objetivo.getInicio() != null && data.isBefore(objetivo.getInicio()))
                || (objetivo.getPrazo() != null && data.isAfter(objetivo.getPrazo()))) {
            throw new DataLancamentoInvalidaException();
        }
        return data;
    }

    private LancamentoResponse resposta(Objetivo objetivo, ObjetivoLancamento lancamento) {
        boolean fora = !RegrasContagemObjetivo.periodoAlvo(objetivo, null, hoje()).contem(lancamento.getData());
        return LancamentoResponse.from(lancamento, fora);
    }

    private LocalDate hoje() {
        return LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
    }
}
