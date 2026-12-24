package com.controlerotina.calendario.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.service.TokenOpaco;
import com.controlerotina.calendario.IcalGerador;
import com.controlerotina.calendario.dto.IcalFeedResponse;
import com.controlerotina.calendario.entity.IcalFeed;
import com.controlerotina.calendario.repository.IcalFeedRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.shared.exception.FeedNaoEncontradoException;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class IcalFeedService {

    /** O feed não tem limite futuro. */
    private static final LocalDate SEM_FIM = LocalDate.of(9999, 12, 31);
    private static final long DURACAO_PRAZO_SEGUNDOS = 15 * 60;

    private final IcalFeedRepository feedRepository;
    private final PlanoRepository planoRepository;
    private final BlocoPlanoRepository blocoPlanoRepository;
    private final TarefaRepository tarefaRepository;
    private final HabitoRepository habitoRepository;
    private final Clock clock;

    public IcalFeedService(
            IcalFeedRepository feedRepository,
            PlanoRepository planoRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            TarefaRepository tarefaRepository,
            HabitoRepository habitoRepository,
            Clock clock
    ) {
        this.feedRepository = feedRepository;
        this.planoRepository = planoRepository;
        this.blocoPlanoRepository = blocoPlanoRepository;
        this.tarefaRepository = tarefaRepository;
        this.habitoRepository = habitoRepository;
        this.clock = clock;
    }

    /** @return o token em claro, que não é guardado. */
    @Transactional
    public String gerar(UUID usuarioId) {
        String token = TokenOpaco.gerar();
        feedRepository.gravarToken(usuarioId, TokenOpaco.hash(token), clock.instant());
        return token;
    }

    @Transactional(readOnly = true)
    public IcalFeedResponse consultar(UUID usuarioId) {
        return feedRepository.findById(usuarioId)
                .map(IcalFeedResponse::from)
                .orElseGet(IcalFeedResponse::inativo);
    }

    @Transactional
    public IcalFeedResponse configurar(UUID usuarioId, LocalTime inicioDia) {
        if (feedRepository.configurarInicio(usuarioId, inicioDia) == 0) {
            throw new FeedNaoEncontradoException();
        }
        return consultar(usuarioId);
    }

    @Transactional
    public void desativar(UUID usuarioId) {
        feedRepository.apagarDoUsuario(usuarioId);
    }

    @Transactional(readOnly = true)
    public String montar(String token) {
        IcalFeed feed = feedRepository.findByTokenHash(TokenOpaco.hash(token))
                .orElseThrow(FeedNaoEncontradoException::new);
        Instant agora = clock.instant();
        LocalDate hoje = LocalDate.ofInstant(agora, PeriodoBRT.ZONE);

        List<IcalGerador.Evento> eventos = new ArrayList<>(eventosDosPlanos(feed, hoje));
        tarefaRepository.findAtivasComPrazoNoPeriodo(
                        feed.getUsuarioId(),
                        StatusTarefa.FINALIZADA,
                        hoje.atStartOfDay(PeriodoBRT.ZONE).toInstant(),
                        SEM_FIM.atStartOfDay(PeriodoBRT.ZONE).toInstant())
                .forEach(t -> eventos.add(IcalGerador.Evento.comHorario(
                        "prazo-" + t.getId() + "@controle-rotina",
                        t.getTitulo(),
                        t.getPrazo(),
                        t.getPrazo().plusSeconds(DURACAO_PRAZO_SEGUNDOS))));
        return IcalGerador.gerar(eventos, agora);
    }

    private List<IcalGerador.Evento> eventosDosPlanos(IcalFeed feed, LocalDate hoje) {
        // ordenado por data e versão decrescente: o primeiro de cada dia é o vigente
        Map<LocalDate, Plano> vigentes = new LinkedHashMap<>();
        planoRepository.findByUsuarioIdAndStatusAndDataBetweenOrderByDataAscVersaoDesc(
                        feed.getUsuarioId(), StatusPlano.APROVADO, hoje, SEM_FIM)
                .forEach(p -> vigentes.putIfAbsent(p.getData(), p));
        if (vigentes.isEmpty()) {
            return List.of();
        }

        List<BlocoPlano> blocos = blocoPlanoRepository.findByPlanoIdInOrderByOrdemAsc(
                vigentes.values().stream().map(Plano::getId).toList());
        Map<UUID, String> tarefas = tarefaRepository
                .findAllById(blocos.stream().map(BlocoPlano::getTarefaId).filter(Objects::nonNull).toList())
                .stream()
                .collect(Collectors.toMap(Tarefa::getId, Tarefa::getTitulo));
        Map<UUID, String> habitos = habitoRepository
                .findAllById(blocos.stream().map(BlocoPlano::getHabitoId).filter(Objects::nonNull).toList())
                .stream()
                .collect(Collectors.toMap(Habito::getId, Habito::getTitulo));
        Function<BlocoPlano, IcalGerador.Bloco> paraBloco = b -> new IcalGerador.Bloco(
                b.getId(),
                b.getTarefaId() != null ? tarefas.get(b.getTarefaId()) : habitos.get(b.getHabitoId()),
                b.getDuracaoMinutos(),
                b.getHoraInicio(),
                b.isForaJanela());
        Map<UUID, List<IcalGerador.Bloco>> porPlano = blocos.stream().collect(Collectors.groupingBy(
                BlocoPlano::getPlanoId, Collectors.mapping(paraBloco, Collectors.toList())));

        return vigentes.values().stream()
                .flatMap(p -> IcalGerador.eventosDoDia(
                        p.getData(), feed.getInicioDia(), porPlano.getOrDefault(p.getId(), List.of())).stream())
                .toList();
    }
}
