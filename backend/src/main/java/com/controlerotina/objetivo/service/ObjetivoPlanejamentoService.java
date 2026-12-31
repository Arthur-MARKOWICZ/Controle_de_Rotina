package com.controlerotina.objetivo.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

import com.controlerotina.habito.dto.CriarHabitoRequest;
import com.controlerotina.habito.service.HabitoService;
import com.controlerotina.objetivo.dto.AlvoLoteRequest;
import com.controlerotina.objetivo.dto.AlvoRequest;
import com.controlerotina.objetivo.dto.CriarObjetivoRequest;
import com.controlerotina.objetivo.dto.ItemLoteObjetivoRequest;
import com.controlerotina.objetivo.dto.ObjetivoResponse;
import com.controlerotina.objetivo.entity.Objetivo;
import com.controlerotina.objetivo.repository.ObjetivoRepository;
import com.controlerotina.shared.exception.AlvoInvalidoException;
import com.controlerotina.shared.exception.LoteMetasEmConflitoException;
import com.controlerotina.shared.exception.LoteMetasInvalidoException;
import com.controlerotina.usuario.repository.UsuarioRepository;

import jakarta.persistence.EntityManager;

/**
 * Criação de várias metas numa transação só: qualquer erro desfaz tudo. A trava na linha do usuário
 * serializa envios iguais, e a repetição devolve o que já existe.
 */
@Service
public class ObjetivoPlanejamentoService {

    static final int METAS_MAXIMO = 20;

    private final ObjetivoService objetivoService;
    private final ObjetivoVinculoService objetivoVinculoService;
    private final HabitoService habitoService;
    private final ObjetivoRepository objetivoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EntityManager entityManager;

    public ObjetivoPlanejamentoService(
            ObjetivoService objetivoService,
            ObjetivoVinculoService objetivoVinculoService,
            HabitoService habitoService,
            ObjetivoRepository objetivoRepository,
            UsuarioRepository usuarioRepository,
            EntityManager entityManager
    ) {
        this.objetivoService = objetivoService;
        this.objetivoVinculoService = objetivoVinculoService;
        this.habitoService = habitoService;
        this.objetivoRepository = objetivoRepository;
        this.usuarioRepository = usuarioRepository;
        this.entityManager = entityManager;
    }

    /** {@code criado} falso: repetição, devolve as metas já gravadas sem alterar. */
    public record Criacao(List<ObjetivoResponse> metas, boolean criado) {
    }

    @Transactional
    public Criacao criar(UUID usuarioId, @Nullable List<ItemLoteObjetivoRequest> pedidas) {
        List<ItemLoteObjetivoRequest> metas = validarLista(pedidas);
        usuarioRepository.findByIdForUpdate(usuarioId).orElseThrow();
        List<UUID> ids = metas.stream().map(ItemLoteObjetivoRequest::id).toList();
        // Sem filtrar por usuário: um id de outra conta nunca pode ser sobrescrito.
        List<Objetivo> existentes = objetivoRepository.findAllById(ids);
        if (!existentes.isEmpty()) {
            return repeticao(usuarioId, ids, existentes);
        }
        List<Objetivo> criadas = new ArrayList<>(metas.size());
        for (int indice = 0; indice < metas.size(); indice++) {
            try {
                criadas.add(criarMeta(usuarioId, metas.get(indice)));
            } catch (ErrorResponseException erro) {
                erro.getBody().setProperty("indice", indice);
                throw erro;
            }
        }
        return new Criacao(objetivoService.respostas(criadas), true);
    }

    private static List<ItemLoteObjetivoRequest> validarLista(@Nullable List<ItemLoteObjetivoRequest> metas) {
        if (metas == null || metas.isEmpty() || metas.size() > METAS_MAXIMO) {
            throw new LoteMetasInvalidoException("Envie de 1 a " + METAS_MAXIMO + " metas.");
        }
        if (metas.stream().map(ItemLoteObjetivoRequest::id).distinct().count() != metas.size()) {
            throw new LoteMetasInvalidoException("Há metas com o mesmo id.");
        }
        return metas;
    }

    private Criacao repeticao(UUID usuarioId, List<UUID> ids, List<Objetivo> existentes) {
        if (existentes.size() != ids.size()
                || existentes.stream().anyMatch(meta -> !meta.getUsuarioId().equals(usuarioId))) {
            throw new LoteMetasEmConflitoException();
        }
        Map<UUID, Objetivo> porId = existentes.stream()
                .collect(Collectors.toMap(Objetivo::getId, Function.identity()));
        return new Criacao(objetivoService.respostas(ids.stream().map(porId::get).toList()), false);
    }

    private Objetivo criarMeta(UUID usuarioId, ItemLoteObjetivoRequest item) {
        CriarHabitoRequest habitoNovo = item.habitoNovo();
        if (item.habitoId() != null && habitoNovo != null) {
            throw new LoteMetasInvalidoException("Escolha um hábito existente ou um novo, não os dois.");
        }
        AlvoLoteRequest alvo = item.alvo();
        boolean somar = alvo != null && Boolean.TRUE.equals(alvo.somarDoHabito());
        if (somar && item.habitoId() == null && habitoNovo == null) {
            throw new AlvoInvalidoException();
        }
        UUID habitoId = habitoNovo == null
                ? item.habitoId()
                : habitoService.criar(usuarioId, semMetas(habitoNovo)).id();
        AlvoRequest alvoDaMeta = alvo == null
                ? null
                : new AlvoRequest(alvo.valor(), somar ? null : alvo.unidade(), somar ? habitoId : null);
        Objetivo objetivo = objetivoService.montar(usuarioId, item.id(), new CriarObjetivoRequest(
                item.titulo(), null, item.inicio(), item.prazo(), alvoDaMeta));
        // persist, nunca save: com o id preenchido o save faria merge.
        entityManager.persist(objetivo);
        if (somar) {
            objetivoVinculoService.vincularHabito(usuarioId, objetivo, habitoId);
        } else if (habitoId != null) {
            objetivoVinculoService.vincular(usuarioId, objetivo, habitoId);
        }
        return objetivo;
    }

    /** O vínculo do hábito novo é com a meta do lote, não com o que vier em {@code objetivoIds}. */
    private static CriarHabitoRequest semMetas(CriarHabitoRequest habito) {
        return new CriarHabitoRequest(
                habito.titulo(), habito.descricao(), habito.tipo(), habito.duracaoMinutos(), habito.unidade(),
                habito.metaDiaria(), habito.diasSemana(), habito.horarioPreferencial(),
                habito.lembretesMinutosAntes(), habito.tagIds(), null);
    }
}
