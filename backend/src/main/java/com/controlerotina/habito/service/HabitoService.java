package com.controlerotina.habito.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.habito.dto.AtualizarHabitoRequest;
import com.controlerotina.habito.dto.CriarHabitoRequest;
import com.controlerotina.habito.dto.HabitoResponse;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.entity.TipoHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.habito.repository.HabitoSpecs;
import com.controlerotina.objetivo.dto.ObjetivoResumoResponse;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.shared.exception.AntecedenciaLembreteInvalidaException;
import com.controlerotina.shared.exception.CamposIncompativeisHabitoException;
import com.controlerotina.shared.exception.LembreteSemHorarioException;
import com.controlerotina.shared.exception.HabitoJaAtivoException;
import com.controlerotina.shared.exception.HabitoTituloDuplicadoException;
import com.controlerotina.shared.exception.MetaDiariaInvalidaException;
import com.controlerotina.shared.exception.TipoHabitoImutavelException;
import com.controlerotina.shared.exception.UnidadeHabitoInvalidaException;
import com.controlerotina.shared.exception.HabitoJaPausadoException;
import com.controlerotina.shared.exception.HabitoNaoEncontradoException;
import com.controlerotina.shared.exception.ReordenacaoInvalidaException;
import com.controlerotina.shared.ordem.Reordenacao;
import com.controlerotina.tag.dto.TagResumoResponse;
import com.controlerotina.tag.service.TagVinculoService;

@Service
public class HabitoService {

    private static final int UNIDADE_MAXIMA = 30;
    private static final Set<Integer> ANTECEDENCIAS = Set.of(0, 5, 10);

    private final HabitoRepository habitoRepository;
    private final HabitoStreakService habitoStreakService;
    private final TagVinculoService tagVinculoService;
    private final ObjetivoVinculoService objetivoVinculoService;
    private final Clock clock;

    public HabitoService(
            HabitoRepository habitoRepository,
            HabitoStreakService habitoStreakService,
            TagVinculoService tagVinculoService,
            ObjetivoVinculoService objetivoVinculoService,
            Clock clock
    ) {
        this.habitoRepository = habitoRepository;
        this.habitoStreakService = habitoStreakService;
        this.tagVinculoService = tagVinculoService;
        this.objetivoVinculoService = objetivoVinculoService;
        this.clock = clock;
    }

    @Transactional
    public HabitoResponse criar(UUID usuarioId, CriarHabitoRequest request) {
        if (habitoRepository.existsByUsuarioIdAndTituloIgnoreCaseAndDeletedAtIsNull(usuarioId, request.titulo())) {
            throw new HabitoTituloDuplicadoException(request.titulo());
        }
        Instant agora = clock.instant();
        TipoHabito tipo = request.tipo() == null ? TipoHabito.TEMPO : request.tipo();
        Habito habito;
        if (tipo == TipoHabito.METRICA) {
            if (request.duracaoMinutos() != null) {
                throw new CamposIncompativeisHabitoException(
                        "Hábito por quantidade não aceita duracaoMinutos.");
            }
            String unidade = validarUnidade(request.unidade());
            int meta = validarMeta(request.metaDiaria());
            habito = Habito.metrica(
                    UUID.randomUUID(),
                    usuarioId,
                    request.titulo(),
                    request.descricao(),
                    unidade,
                    meta,
                    request.diasSemana(),
                    request.horarioPreferencial(),
                    agora,
                    agora
            );
        } else {
            if (request.unidade() != null || request.metaDiaria() != null) {
                throw new CamposIncompativeisHabitoException(
                        "Hábito por tempo não aceita unidade nem metaDiaria.");
            }
            if (request.duracaoMinutos() == null) {
                throw new CamposIncompativeisHabitoException("Hábito por tempo exige duracaoMinutos.");
            }
            habito = new Habito(
                    UUID.randomUUID(),
                    usuarioId,
                    request.titulo(),
                    request.descricao(),
                    request.duracaoMinutos(),
                    request.diasSemana(),
                    request.horarioPreferencial(),
                    StatusHabito.ATIVO,
                    0,
                    0,
                    agora,
                    agora
            );
        }
        habito.definirLembretes(validarLembretes(request.lembretesMinutosAntes(), request.horarioPreferencial()));
        habito.definirOrdem(habitoRepository.findMaxOrdemAtivos(usuarioId) + 1, agora);
        Habito salvo = habitoRepository.save(habito);
        habitoRepository.flush();
        List<TagResumoResponse> tags = tagVinculoService.substituirTagsHabito(
                usuarioId,
                salvo.getId(),
                request.tagIds()
        );
        List<ObjetivoResumoResponse> objetivos = objetivoVinculoService.substituirObjetivosHabito(
                usuarioId,
                salvo.getId(),
                request.objetivoIds()
        );
        return HabitoResponse.from(salvo, tags, null, objetivos);
    }

    @Transactional
    public Page<HabitoResponse> listar(
            UUID usuarioId,
            StatusHabito status,
            boolean incluirDeletadas,
            boolean somenteDeletadas,
            List<UUID> tagIds,
            Pageable pageable
    ) {
        List<UUID> filtroTagIds = tagIds == null
                ? List.of()
                : tagIds.stream().filter(Objects::nonNull).distinct().toList();

        Specification<Habito> spec = Specification.allOf(
                HabitoSpecs.doUsuario(usuarioId),
                HabitoSpecs.comStatus(status),
                HabitoSpecs.filtroDelecao(incluirDeletadas, somenteDeletadas),
                HabitoSpecs.comAlgumaTag(filtroTagIds)
        );

        Page<Habito> pagina = habitoRepository.findAll(spec, pageable);
        List<Habito> alterados = habitoStreakService.aplicarQuebraPreguicosaEmLote(pagina.getContent());
        if (!alterados.isEmpty()) {
            habitoRepository.saveAll(alterados);
        }

        List<UUID> idsDaPagina = pagina.getContent().stream().map(Habito::getId).toList();
        Map<UUID, List<TagResumoResponse>> tagsPorHabito = tagVinculoService.mapearTagsPorHabito(idsDaPagina);
        Map<UUID, List<ObjetivoResumoResponse>> objetivosPorHabito =
                objetivoVinculoService.mapearObjetivosPorHabito(idsDaPagina);

        List<HabitoResponse> conteudo = new ArrayList<>();
        for (Habito h : pagina.getContent()) {
            List<TagResumoResponse> tags = tagsPorHabito.getOrDefault(h.getId(), List.of());
            Integer score = filtroTagIds.isEmpty()
                    ? null
                    : TagVinculoService.matchScore(
                            tags.stream().map(TagResumoResponse::id).toList(),
                            filtroTagIds
                    );
            conteudo.add(HabitoResponse.from(
                    h, tags, score, objetivosPorHabito.getOrDefault(h.getId(), List.of())));
        }

        if (filtroTagIds.size() >= 2) {
            conteudo.sort(Comparator
                    .comparing((HabitoResponse r) -> r.tagMatchScore() == null ? 0 : r.tagMatchScore())
                    .reversed());
        }

        return new PageImpl<>(conteudo, pageable, pagina.getTotalElements());
    }

    @Transactional
    public HabitoResponse buscarPorId(UUID usuarioId, UUID id) {
        Habito habito = buscarDoUsuario(usuarioId, id);
        if (habitoStreakService.aplicarQuebraPreguicosa(habito)) {
            habitoRepository.save(habito);
        }
        return HabitoResponse.from(
                habito,
                tagVinculoService.listarTagsHabito(habito.getId()),
                null,
                objetivoVinculoService.listarObjetivosHabito(habito.getId())
        );
    }

    @Transactional
    public HabitoResponse atualizar(UUID usuarioId, UUID id, AtualizarHabitoRequest request) {
        Habito habito = buscarDoUsuario(usuarioId, id);
        validarAtualizacaoPorTipo(habito, request);
        if (request.titulo() != null && habitoRepository
                .existsByUsuarioIdAndTituloIgnoreCaseAndIdNotAndDeletedAtIsNull(usuarioId, request.titulo(), id)) {
            throw new HabitoTituloDuplicadoException(request.titulo());
        }
        LocalTime horarioResultante = request.horarioPreferencial() != null
                ? request.horarioPreferencial()
                : request.horarioPreferencialPresente() ? null : habito.getHorarioPreferencial();
        Set<Integer> lembretes = request.lembretesMinutosAntesPresente()
                ? validarLembretes(request.lembretesMinutosAntes(), horarioResultante)
                : horarioResultante == null ? Set.of() : null;
        habito.atualizar(
                request.titulo(),
                request.descricao(),
                request.duracaoMinutos(),
                request.diasSemana(),
                request.horarioPreferencial(),
                request.horarioPreferencialPresente() && request.horarioPreferencial() == null,
                clock.instant()
        );
        if (lembretes != null) {
            habito.definirLembretes(lembretes);
        }
        if (habito.isMetrica()) {
            habito.atualizarMetrica(
                    request.unidade() == null ? null : validarUnidade(request.unidade()),
                    request.metaDiaria() == null ? null : validarMeta(request.metaDiaria()),
                    clock.instant()
            );
        }
        List<TagResumoResponse> tags = request.tagIdsPresente()
                ? tagVinculoService.substituirTagsHabito(usuarioId, habito.getId(), request.tagIds())
                : tagVinculoService.listarTagsHabito(habito.getId());
        List<ObjetivoResumoResponse> objetivos = request.objetivoIdsPresente()
                ? objetivoVinculoService.substituirObjetivosHabito(
                        usuarioId, habito.getId(), request.objetivoIds())
                : objetivoVinculoService.listarObjetivosHabito(habito.getId());
        return HabitoResponse.from(habito, tags, null, objetivos);
    }

    @Transactional
    public HabitoResponse pausar(UUID usuarioId, UUID id) {
        Habito habito = buscarNaoDeletado(usuarioId, id);
        if (habito.getStatus() == StatusHabito.PAUSADO) {
            throw new HabitoJaPausadoException();
        }
        habito.pausar(clock.instant());
        return HabitoResponse.from(
                habito,
                tagVinculoService.listarTagsHabito(habito.getId()),
                null,
                objetivoVinculoService.listarObjetivosHabito(habito.getId())
        );
    }

    @Transactional
    public HabitoResponse reativar(UUID usuarioId, UUID id) {
        Habito habito = buscarNaoDeletado(usuarioId, id);
        if (habito.getStatus() == StatusHabito.ATIVO) {
            throw new HabitoJaAtivoException();
        }
        habito.reativar(clock.instant());
        return HabitoResponse.from(
                habito,
                tagVinculoService.listarTagsHabito(habito.getId()),
                null,
                objetivoVinculoService.listarObjetivosHabito(habito.getId())
        );
    }

    @Transactional
    public void excluir(UUID usuarioId, UUID id) {
        Habito habito = buscarDoUsuario(usuarioId, id);
        if (habito.isDeletado()) {
            throw new HabitoNaoEncontradoException();
        }
        habito.softDelete(clock.instant());
    }

    @Transactional
    public HabitoResponse restaurar(UUID usuarioId, UUID id) {
        Habito habito = buscarDoUsuario(usuarioId, id);
        if (!habito.isDeletado()) {
            throw new HabitoNaoEncontradoException();
        }
        habito.restore(clock.instant());
        return HabitoResponse.from(
                habito,
                tagVinculoService.listarTagsHabito(habito.getId()),
                null,
                objetivoVinculoService.listarObjetivosHabito(habito.getId())
        );
    }

    @Transactional
    public void reordenar(UUID usuarioId, List<UUID> ids) {
        List<Habito> itens = habitoRepository.findAllById(ids);
        if (itens.size() != ids.size() || itens.stream().anyMatch(h -> !h.getUsuarioId().equals(usuarioId))) {
            throw new HabitoNaoEncontradoException();
        }
        boolean deletados = itens.get(0).isDeletado();
        if (itens.stream().anyMatch(h -> h.isDeletado() != deletados)) {
            throw new ReordenacaoInvalidaException("Não misture hábitos excluídos e ativos.");
        }
        List<Habito> atuais = deletados
                ? habitoRepository.findByUsuarioIdAndDeletedAtIsNotNullOrderByOrdemAscCreatedAtAsc(usuarioId)
                : habitoRepository.findByUsuarioIdAndDeletedAtIsNullOrderByOrdemAscCreatedAtAsc(usuarioId);
        List<Habito> reordenados = Reordenacao.aplicar(atuais, ids, Habito::getId);
        Instant agora = clock.instant();
        for (int i = 0; i < reordenados.size(); i++) {
            reordenados.get(i).definirOrdem(i, agora);
        }
        habitoRepository.saveAll(reordenados);
    }

    private static void validarAtualizacaoPorTipo(Habito habito, AtualizarHabitoRequest request) {
        if (request.tipo() != null && request.tipo() != habito.getTipo()) {
            throw new TipoHabitoImutavelException();
        }
        if (habito.isMetrica() && request.duracaoMinutos() != null) {
            throw new CamposIncompativeisHabitoException("Hábito por quantidade não aceita duracaoMinutos.");
        }
        if (!habito.isMetrica() && (request.unidade() != null || request.metaDiaria() != null)) {
            throw new CamposIncompativeisHabitoException("Hábito por tempo não aceita unidade nem metaDiaria.");
        }
        if (habito.isMetrica()) {
            if (request.unidade() != null) {
                validarUnidade(request.unidade());
            }
            if (request.metaDiaria() != null) {
                validarMeta(request.metaDiaria());
            }
        }
    }

    private static Set<Integer> validarLembretes(List<Integer> valores, LocalTime horario) {
        Set<Integer> lembretes = new HashSet<>();
        for (Integer v : valores == null ? List.<Integer>of() : valores) {
            if (v == null || !ANTECEDENCIAS.contains(v)) {
                throw new AntecedenciaLembreteInvalidaException(v);
            }
            lembretes.add(v);
        }
        if (!lembretes.isEmpty() && horario == null) {
            throw new LembreteSemHorarioException();
        }
        return lembretes;
    }

    private static String validarUnidade(String unidade) {
        if (unidade == null || unidade.isBlank() || unidade.trim().length() > UNIDADE_MAXIMA) {
            throw new UnidadeHabitoInvalidaException();
        }
        return unidade.trim();
    }

    private static int validarMeta(Integer meta) {
        if (meta == null || meta < 1 || meta > MetaDiariaInvalidaException.META_MAXIMA) {
            throw new MetaDiariaInvalidaException();
        }
        return meta;
    }

    private Habito buscarNaoDeletado(UUID usuarioId, UUID id) {
        Habito habito = buscarDoUsuario(usuarioId, id);
        if (habito.isDeletado()) {
            throw new HabitoNaoEncontradoException();
        }
        return habito;
    }

    private Habito buscarDoUsuario(UUID usuarioId, UUID id) {
        return habitoRepository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(HabitoNaoEncontradoException::new);
    }
}
