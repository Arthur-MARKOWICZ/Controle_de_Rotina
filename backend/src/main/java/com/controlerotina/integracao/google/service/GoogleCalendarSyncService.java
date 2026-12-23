package com.controlerotina.integracao.google.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.integracao.google.client.CompromissoGoogle;
import com.controlerotina.integracao.google.client.EventoGoogle;
import com.controlerotina.integracao.google.client.GoogleCalendarClient;
import com.controlerotina.integracao.google.client.GoogleOAuthClient;
import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;
import com.controlerotina.integracao.google.entity.GoogleCalendarEvento;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;
import com.controlerotina.integracao.google.repository.GoogleCalendarConexaoRepository;
import com.controlerotina.integracao.google.repository.GoogleCalendarEventoRepository;
import com.controlerotina.integracao.google.repository.GoogleCalendarOcupacaoRepository;
import com.controlerotina.integracao.google.service.DiferencaGoogle.Desejado;
import com.controlerotina.integracao.google.service.DiferencaGoogle.Existente;
import com.controlerotina.shared.exception.GoogleAcessoRevogadoException;
import com.controlerotina.shared.exception.GoogleCalendarNaoEncontradoException;
import com.controlerotina.shared.exception.GoogleIndisponivelException;
import com.controlerotina.tarefa.repository.TarefaRepository;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Reconciliação das tarefas com o calendário dedicado do Google (design D6 a D10). Cada chamada ao Google
 * acontece fora de transação e o resultado é gravado logo depois, em transação curta. O que mudou direto no Google é refeito, porque o app é a fonte
 * da verdade. No fim da rodada, a ocupação da agenda principal (se o desconto está ativo) é relida.
 *
 * <p>{@code shortcut:} a lease dura 2 min e não é renovada; uma carga inicial enorme pode passar disso e
 * ser repetida por outra rodada (idempotente, só gasta cota). Renovar a lease por lote se alguém notar.
 */
@Service
public class GoogleCalendarSyncService {

    private static final Logger log = LoggerFactory.getLogger(GoogleCalendarSyncService.class);
    static final Duration LEASE = Duration.ofMinutes(2);
    static final int DIAS_A_FRENTE = 30;

    private final GoogleCalendarProperties properties;
    private final GoogleCalendarConexaoRepository conexaoRepository;
    private final GoogleCalendarEventoRepository eventoRepository;
    private final GoogleCalendarOcupacaoRepository ocupacaoRepository;
    private final TarefaRepository tarefaRepository;
    private final GoogleOAuthClient oauth;
    private final GoogleCalendarClient calendario;
    private final TokenCifrador cifrador;
    private final Executor executor;
    private final Clock clock;
    private final Counter falhas;
    private final TransactionTemplate escrita;

    public GoogleCalendarSyncService(
            GoogleCalendarProperties properties,
            GoogleCalendarConexaoRepository conexaoRepository,
            GoogleCalendarEventoRepository eventoRepository,
            GoogleCalendarOcupacaoRepository ocupacaoRepository,
            TarefaRepository tarefaRepository,
            GoogleOAuthClient oauth,
            GoogleCalendarClient calendario,
            @Qualifier("googleTokenCifrador") TokenCifrador cifrador,
            @Qualifier("googleSyncExecutor") Executor executor,
            Clock clock,
            MeterRegistry meterRegistry,
            PlatformTransactionManager transactionManager
    ) {
        this.properties = properties;
        this.conexaoRepository = conexaoRepository;
        this.eventoRepository = eventoRepository;
        this.ocupacaoRepository = ocupacaoRepository;
        this.tarefaRepository = tarefaRepository;
        this.oauth = oauth;
        this.calendario = calendario;
        this.cifrador = cifrador;
        this.executor = executor;
        this.clock = clock;
        this.falhas = meterRegistry.counter("rotina.job.falhas", "job", "google-calendar-sync");
        this.escrita = new TransactionTemplate(transactionManager);
    }

    /** Sincroniza o usuário agora, na thread atual. Sem conexão ativa, sem configuração ou com lease alheia, não faz nada. */
    public void sincronizar(UUID usuarioId) {
        if (!properties.disponivel()) {
            return;
        }
        GoogleCalendarConexao encontrada = conexaoRepository.findByUsuarioId(usuarioId)
                .filter(c -> c.getSituacao() == SituacaoConexaoGoogle.ATIVA).orElse(null);
        if (encontrada == null) {
            return;
        }
        UUID conexaoId = encontrada.getId();
        Instant agora = clock.instant();
        if (conexaoRepository.adquirirLease(conexaoId, agora, agora.plus(LEASE)) == 0) {
            return;
        }
        try {
            GoogleCalendarConexao conexao = conexaoRepository.findById(conexaoId)
                    .filter(c -> c.getSituacao() == SituacaoConexaoGoogle.ATIVA).orElse(null);
            if (conexao != null) {
                rodada(conexao);
            }
        } catch (GoogleAcessoRevogadoException e) {
            conexaoRepository.findById(conexaoId).ifPresent(c -> {
                c.revogar();
                conexaoRepository.save(c);
            });
            ocupacaoRepository.deletarPorConexaoId(conexaoId);
            log.warn("Acesso ao Google Calendar revogado; conexão marcada como REVOGADA");
        } catch (GoogleIndisponivelException e) {
            log.warn("Google indisponível; a rodada de sincronização fica para o próximo ciclo");
        } finally {
            conexaoRepository.liberarLease(conexaoId);
        }
    }

    /**
     * Agenda a sincronização no executor de uma thread, sem bloquear quem chama. Qualquer falha é logada
     * (só a classe da exceção, nunca token) e nunca volta para o chamador.
     */
    public void agendar(UUID usuarioId) {
        try {
            executor.execute(() -> {
                try {
                    sincronizar(usuarioId);
                } catch (RuntimeException e) {
                    falhas.increment();
                    log.warn("Falha na sincronização com o Google Calendar: {}", e.getClass().getSimpleName());
                }
            });
        } catch (RuntimeException e) {
            falhas.increment();
            log.warn("Sincronização com o Google Calendar não foi agendada: {}", e.getClass().getSimpleName());
        }
    }

    /** Carga inicial ao confirmar a conexão (design D12): mesmo caminho do gatilho. */
    public void agendarCargaInicial(UUID usuarioId) {
        agendar(usuarioId);
    }

    private void rodada(GoogleCalendarConexao conexao) {
        String access = oauth.renovarAccessToken(cifrador.decifrar(conexao.getRefreshTokenCifrado()));
        try {
            reconciliar(conexao, access);
        } catch (GoogleCalendarNaoEncontradoException e) {
            // O calendário sumiu: recria, descarta os vínculos antigos e refaz uma vez.
            conexao.trocarCalendario(calendario.criarCalendario(access));
            conexaoRepository.atualizarCalendario(conexao.getId(), conexao.getCalendarId());
            eventoRepository.deletarPorConexaoId(conexao.getId());
            reconciliar(conexao, access);
        }
        lerOcupacao(conexao, access);
    }

    private void lerOcupacao(GoogleCalendarConexao conexao, String access) {
        LocalTime inicio = conexao.getOcupacaoInicio();
        LocalTime fim = conexao.getOcupacaoFim();
        if (!conexao.isPermissaoAgenda() || inicio == null || fim == null) {
            return;
        }
        LocalDate hoje = LocalDate.ofInstant(clock.instant(), PeriodoBRT.ZONE);
        LocalDate ultimo = hoje.plusDays(DIAS_A_FRENTE);
        List<CompromissoGoogle> compromissos = calendario.listarCompromissos(access,
                hoje.atStartOfDay(PeriodoBRT.ZONE).toInstant(),
                ultimo.plusDays(1).atStartOfDay(PeriodoBRT.ZONE).toInstant());
        Map<LocalDate, Integer> minutos = OcupacaoGoogle.minutosPorDia(compromissos, inicio, fim, hoje, ultimo);
        // A janela pode ter mudado (ou sido desativada) durante a leitura. O lock segura PUT e DELETE até gravar.
        escrita.executeWithoutResult(status -> conexaoRepository.travarPorId(conexao.getId())
                .filter(c -> c.getSituacao() == SituacaoConexaoGoogle.ATIVA
                        && Objects.equals(c.getOcupacaoInicio(), inicio) && Objects.equals(c.getOcupacaoFim(), fim))
                .ifPresent(c -> ocupacaoRepository.substituir(c.getId(), hoje, ultimo, minutos)));
    }

    private void reconciliar(GoogleCalendarConexao conexao, String access) {
        String calId = conexao.getCalendarId();
        UUID conexaoId = conexao.getId();
        List<Desejado> desejados = DiferencaGoogle.desejados(conexao.getUsuarioId(),
                tarefaRepository.findByUsuarioIdAndDeletedAtIsNullAndPrazoIsNotNullAndStatusIn(
                        conexao.getUsuarioId(), DiferencaGoogle.STATUS_ELEGIVEIS));
        Map<UUID, EventoGoogle> noGoogle = calendario.listarEventos(access, calId).stream()
                .collect(Collectors.toMap(EventoGoogle::tarefaId, Function.identity(), (a, b) -> a));
        List<Existente> existentes = eventoRepository.findByConexaoId(conexaoId).stream().map(v -> {
            EventoGoogle g = noGoogle.get(v.getTarefaId());
            return g == null ? new Existente(v.getTarefaId(), null, null)
                    : new Existente(v.getTarefaId(), g.dia(), g.titulo());
        }).toList();

        DiferencaGoogle.Resultado diferenca = DiferencaGoogle.calcular(desejados, existentes);
        for (Desejado d : diferenca.criar()) {
            porTarefa(d.tarefaId(), () -> {
                // 409 = id determinístico já ocupado (outra rodada criou, ou evento cancelled): tenta atualizar.
                if (!calendario.criarEvento(access, calId, d.tarefaId(), d.dia(), d.titulo())
                        && !calendario.atualizarEvento(access, calId, d.tarefaId(), d.dia(), d.titulo())) {
                    semEvento(d);
                    return;
                }
                gravarVinculo(conexaoId, d);
            });
        }
        for (Desejado d : diferenca.atualizar()) {
            porTarefa(d.tarefaId(), () -> {
                // Sumiu ou foi apagado no Google (PUT devolve false): recria. 409 aqui = outra rodada criou antes.
                if (!calendario.atualizarEvento(access, calId, d.tarefaId(), d.dia(), d.titulo())
                        && !calendario.criarEvento(access, calId, d.tarefaId(), d.dia(), d.titulo())) {
                    semEvento(d);
                    return;
                }
                gravarVinculo(conexaoId, d);
            });
        }
        for (UUID tarefaId : diferenca.apagar()) {
            porTarefa(tarefaId, () -> {
                calendario.apagarEvento(access, calId, tarefaId);
                eventoRepository.deleteById(tarefaId);
            });
        }
    }

    /** Nem PUT nem POST deram evento: não grava vínculo; a próxima rodada tenta de novo. */
    private void semEvento(Desejado d) {
        // shortcut: sem fallback de id com sufixo (design D7), fica para depois do spike 1.2.
        log.warn("Evento da tarefa {} não pôde ser criado nem atualizado (id ocupado por evento cancelado?)", d.tarefaId());
    }

    private void gravarVinculo(UUID conexaoId, Desejado d) {
        eventoRepository.save(new GoogleCalendarEvento(d.tarefaId(), conexaoId, d.dia(), d.titulo(), clock.instant()));
    }

    /** Erro só da tarefa (ex.: banco) é logado e a rodada segue; erro do Google para a rodada. */
    private void porTarefa(UUID tarefaId, Runnable operacao) {
        try {
            operacao.run();
        } catch (GoogleAcessoRevogadoException | GoogleIndisponivelException | GoogleCalendarNaoEncontradoException e) {
            throw e;
        } catch (RuntimeException e) {
            falhas.increment();
            log.warn("Falha ao sincronizar a tarefa {}: {}", tarefaId, e.getClass().getSimpleName());
        }
    }
}
