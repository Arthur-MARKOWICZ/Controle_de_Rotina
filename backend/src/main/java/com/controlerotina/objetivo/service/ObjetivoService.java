package com.controlerotina.objetivo.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.objetivo.dto.AlvoRequest;
import com.controlerotina.objetivo.dto.AtualizarObjetivoRequest;
import com.controlerotina.objetivo.dto.CriarObjetivoRequest;
import com.controlerotina.objetivo.dto.ObjetivoAlvoResponse;
import com.controlerotina.objetivo.dto.ObjetivoProgressoResponse;
import com.controlerotina.objetivo.dto.ObjetivoResponse;
import com.controlerotina.objetivo.entity.Objetivo;
import com.controlerotina.objetivo.entity.StatusObjetivo;
import com.controlerotina.objetivo.repository.ObjetivoRepository;
import com.controlerotina.objetivo.repository.ObjetivoSpecs;
import com.controlerotina.shared.exception.AlvoInvalidoException;
import com.controlerotina.shared.exception.CombinacaoStatusInvalidaException;
import com.controlerotina.shared.exception.FiltroPeriodoInvalidoException;
import com.controlerotina.shared.exception.ObjetivoArquivadoException;
import com.controlerotina.shared.exception.ObjetivoJaArquivadoException;
import com.controlerotina.shared.exception.ObjetivoJaAtivoException;
import com.controlerotina.shared.exception.ObjetivoJaConcluidoException;
import com.controlerotina.shared.exception.ObjetivoNaoEncontradoException;
import com.controlerotina.shared.exception.PeriodoInvalidoException;
import com.controlerotina.shared.exception.PrazoNoPassadoException;

@Service
public class ObjetivoService {

    private static final int ANO_MINIMO = 2000;
    private static final int ANO_MAXIMO = 2100;

    private final ObjetivoRepository objetivoRepository;
    private final ObjetivoVinculoService objetivoVinculoService;
    private final ObjetivoProgressoService objetivoProgressoService;
    private final ObjetivoAlvoService objetivoAlvoService;
    private final Clock clock;

    public ObjetivoService(
            ObjetivoRepository objetivoRepository,
            ObjetivoVinculoService objetivoVinculoService,
            ObjetivoProgressoService objetivoProgressoService,
            ObjetivoAlvoService objetivoAlvoService,
            Clock clock
    ) {
        this.objetivoRepository = objetivoRepository;
        this.objetivoVinculoService = objetivoVinculoService;
        this.objetivoProgressoService = objetivoProgressoService;
        this.objetivoAlvoService = objetivoAlvoService;
        this.clock = clock;
    }

    @Transactional
    public ObjetivoResponse criar(UUID usuarioId, CriarObjetivoRequest request) {
        Objetivo salvo = objetivoRepository.save(montar(usuarioId, UUID.randomUUID(), request));
        if (salvo.getAlvoHabitoId() != null) {
            objetivoVinculoService.vincularHabito(usuarioId, salvo, salvo.getAlvoHabitoId());
        }
        return ObjetivoResponse.from(salvo, null, alvoDe(salvo));
    }

    /** Valida e monta a meta, sem gravar nem vincular a fonte do alvo. Regras comuns à criação em lote. */
    public Objetivo montar(UUID usuarioId, UUID id, CriarObjetivoRequest request) {
        if (request.prazo() != null && request.prazo().isBefore(hoje())) {
            throw new PrazoNoPassadoException();
        }
        validarPeriodo(request.inicio(), request.prazo());
        validarAlvo(request.alvo());
        Objetivo objetivo = new Objetivo(
                id,
                usuarioId,
                request.titulo(),
                request.descricao(),
                request.prazo(),
                clock.instant()
        );
        objetivo.definirInicio(request.inicio());
        definirAlvo(objetivo, request.alvo());
        return objetivo;
    }

    @Transactional(readOnly = true)
    public Page<ObjetivoResponse> listar(
            UUID usuarioId,
            List<StatusObjetivo> status,
            @Nullable Integer ano,
            boolean semPeriodo,
            Pageable pageable
    ) {
        Set<StatusObjetivo> filtroStatus = normalizarStatus(status);
        Specification<Objetivo> spec = Specification.allOf(
                ObjetivoSpecs.doUsuario(usuarioId),
                ObjetivoSpecs.comStatus(filtroStatus)
        ).and(filtroPeriodo(ano, semPeriodo));
        Page<Objetivo> pagina = objetivoRepository.findAll(spec, comOrdemPadrao(pageable, filtroStatus));
        return new PageImpl<>(respostas(pagina.getContent()), pagina.getPageable(), pagina.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ObjetivoResponse buscarPorId(UUID usuarioId, UUID id) {
        return comProgresso(buscarDoUsuario(usuarioId, id));
    }

    @Transactional
    public ObjetivoResponse atualizar(UUID usuarioId, UUID id, AtualizarObjetivoRequest request) {
        Objetivo objetivo = buscarDoUsuario(usuarioId, id);
        if (prazoNovoNoPassado(objetivo, request)) {
            throw new PrazoNoPassadoException();
        }
        LocalDate inicio = request.inicioPresente() ? request.inicio() : objetivo.getInicio();
        validarPeriodo(inicio, request.prazoPresente() ? request.prazo() : objetivo.getPrazo());
        validarAlvo(request.alvo());
        if (request.alvoPresente()) {
            vincularFonteNova(usuarioId, objetivo, request.alvo());
            definirAlvo(objetivo, request.alvo());
        }
        objetivo.definirInicio(inicio);
        objetivo.atualizar(
                request.titulo(),
                request.descricao(),
                request.prazoPresente(),
                request.prazo(),
                clock.instant()
        );
        return comProgresso(objetivo);
    }

    @Transactional
    public ObjetivoResponse concluir(UUID usuarioId, UUID id) {
        Objetivo objetivo = buscarDoUsuario(usuarioId, id);
        switch (objetivo.getStatus()) {
            case CONCLUIDO -> throw new ObjetivoJaConcluidoException();
            case ARQUIVADO -> throw new ObjetivoArquivadoException();
            case ATIVO -> objetivo.concluir(clock.instant());
        }
        return comProgresso(objetivo);
    }

    @Transactional
    public ObjetivoResponse arquivar(UUID usuarioId, UUID id) {
        Objetivo objetivo = buscarDoUsuario(usuarioId, id);
        if (objetivo.getStatus() == StatusObjetivo.ARQUIVADO) {
            throw new ObjetivoJaArquivadoException();
        }
        objetivo.arquivar(clock.instant());
        return comProgresso(objetivo);
    }

    @Transactional
    public ObjetivoResponse reabrir(UUID usuarioId, UUID id) {
        Objetivo objetivo = buscarDoUsuario(usuarioId, id);
        if (objetivo.getStatus() == StatusObjetivo.ATIVO) {
            throw new ObjetivoJaAtivoException();
        }
        objetivo.reabrir(clock.instant());
        return comProgresso(objetivo);
    }

    private static Specification<Objetivo> filtroPeriodo(@Nullable Integer ano, boolean semPeriodo) {
        if (ano == null) {
            return semPeriodo ? ObjetivoSpecs.semPeriodo() : Specification.unrestricted();
        }
        if (semPeriodo || ano < ANO_MINIMO || ano > ANO_MAXIMO) {
            throw new FiltroPeriodoInvalidoException();
        }
        return ObjetivoSpecs.tocaAno(ano);
    }

    private static void validarPeriodo(@Nullable LocalDate inicio, @Nullable LocalDate prazo) {
        if (inicio != null && prazo != null && inicio.isAfter(prazo)) {
            throw new PeriodoInvalidoException();
        }
    }

    /** Progresso e alvo de várias metas num número fixo de consultas, na ordem recebida. */
    public List<ObjetivoResponse> respostas(List<Objetivo> objetivos) {
        if (objetivos.isEmpty()) {
            return List.of();
        }
        Map<UUID, ObjetivoConjunto> conjuntos = objetivoVinculoService.resolverConjuntos(
                objetivos.stream().map(Objetivo::getId).toList());
        Map<UUID, ObjetivoProgressoResponse> progressos = objetivoProgressoService.calcularLote(objetivos, conjuntos);
        Map<UUID, ObjetivoAlvoResponse> alvos = objetivoAlvoService.calcularLote(objetivos);
        return objetivos.stream()
                .map(objetivo -> ObjetivoResponse.from(
                        objetivo, progressos.get(objetivo.getId()), alvos.get(objetivo.getId())))
                .toList();
    }

    private ObjetivoResponse comProgresso(Objetivo objetivo) {
        ObjetivoConjunto conjunto = objetivoVinculoService.resolverConjunto(objetivo.getId());
        return ObjetivoResponse.from(
                objetivo, objetivoProgressoService.calcular(objetivo, conjunto), alvoDe(objetivo));
    }

    private @Nullable ObjetivoAlvoResponse alvoDe(Objetivo objetivo) {
        return objetivoAlvoService.calcularLote(List.of(objetivo)).get(objetivo.getId());
    }

    private static void validarAlvo(@Nullable AlvoRequest alvo) {
        if (alvo == null) {
            return;
        }
        Integer valor = alvo.valor();
        String unidade = alvo.unidade();
        boolean fonteUnica = (unidade == null) != (alvo.habitoId() == null);
        if (valor == null || valor < 1 || valor > Objetivo.ALVO_VALOR_MAXIMO || !fonteUnica
                || (unidade != null && (unidade.isEmpty() || unidade.length() > Objetivo.ALVO_UNIDADE_MAXIMA))) {
            throw new AlvoInvalidoException();
        }
    }

    /** A fonte que não mudou não é revalidada: o hábito pode ter sido excluído e a soma continua. */
    private void vincularFonteNova(UUID usuarioId, Objetivo objetivo, @Nullable AlvoRequest alvo) {
        if (alvo != null && alvo.habitoId() != null && !alvo.habitoId().equals(objetivo.getAlvoHabitoId())) {
            objetivoVinculoService.vincularHabito(usuarioId, objetivo, alvo.habitoId());
        }
    }

    private static void definirAlvo(Objetivo objetivo, @Nullable AlvoRequest alvo) {
        if (alvo == null) {
            objetivo.definirAlvo(null, null, null);
        } else {
            objetivo.definirAlvo(alvo.valor(), alvo.unidade(), alvo.habitoId());
        }
    }

    private boolean prazoNovoNoPassado(Objetivo objetivo, AtualizarObjetivoRequest request) {
        LocalDate prazo = request.prazo();
        return request.prazoPresente()
                && prazo != null
                && !prazo.equals(objetivo.getPrazo())
                && prazo.isBefore(hoje());
    }

    private LocalDate hoje() {
        return LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
    }

    /** Sem status → só ATIVO. ATIVO misturado com encerrados não tem ordem definida, então é recusado. */
    private static Set<StatusObjetivo> normalizarStatus(List<StatusObjetivo> status) {
        if (status == null || status.isEmpty()) {
            return EnumSet.of(StatusObjetivo.ATIVO);
        }
        Set<StatusObjetivo> conjunto = EnumSet.copyOf(status);
        if (conjunto.contains(StatusObjetivo.ATIVO) && conjunto.size() > 1) {
            throw new CombinacaoStatusInvalidaException();
        }
        return conjunto;
    }

    private static Pageable comOrdemPadrao(Pageable pageable, Set<StatusObjetivo> status) {
        if (pageable.getSort().isSorted()) {
            return pageable;
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), ordemPadrao(status));
    }

    private static Sort ordemPadrao(Set<StatusObjetivo> status) {
        if (status.contains(StatusObjetivo.ATIVO)) {
            return Sort.by(Sort.Order.asc("prazo").nullsLast(), Sort.Order.asc("createdAt"));
        }
        // Encerrados: pela data em que foram encerrados (conclusão, senão arquivamento).
        return Sort.by(Sort.Order.desc("encerradoEm"), Sort.Order.desc("createdAt"));
    }

    private Objetivo buscarDoUsuario(UUID usuarioId, UUID id) {
        return objetivoRepository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(ObjetivoNaoEncontradoException::new);
    }
}
