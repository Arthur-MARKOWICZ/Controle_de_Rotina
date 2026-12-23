package com.controlerotina.integracao.google.service;

import java.time.LocalTime;
import java.util.Map;
import com.controlerotina.integracao.google.client.CompromissoGoogle;
import com.controlerotina.integracao.google.repository.GoogleCalendarOcupacaoRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import com.controlerotina.integracao.google.ChaveGoogleTeste;
import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.google.client.EventoGoogle;
import com.controlerotina.integracao.google.client.GoogleCalendarClient;
import com.controlerotina.integracao.google.client.GoogleOAuthClient;
import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;
import com.controlerotina.integracao.google.entity.GoogleCalendarEvento;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;
import com.controlerotina.integracao.google.repository.GoogleCalendarConexaoRepository;
import com.controlerotina.integracao.google.repository.GoogleCalendarEventoRepository;
import com.controlerotina.shared.exception.GoogleAcessoRevogadoException;
import com.controlerotina.shared.exception.GoogleCalendarNaoEncontradoException;
import com.controlerotina.shared.exception.GoogleIndisponivelException;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

class GoogleCalendarSyncServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-01T12:00:00Z");
    private static final Instant PRAZO = Instant.parse("2026-12-10T15:00:00Z");
    private static final LocalDate DIA = LocalDate.of(2026, 12, 10);
    private static final String CAL = "cal-1";
    private static final String AT = "access-token-1";

    private final UUID usuario = UUID.randomUUID();
    private final GoogleCalendarConexaoRepository conexaoRepository = mock(GoogleCalendarConexaoRepository.class);
    private final GoogleCalendarEventoRepository eventoRepository = mock(GoogleCalendarEventoRepository.class);
    private final TarefaRepository tarefaRepository = mock(TarefaRepository.class);
    private final GoogleCalendarOcupacaoRepository ocupacaoRepository = mock(GoogleCalendarOcupacaoRepository.class);
    private final GoogleOAuthClient oauth = mock(GoogleOAuthClient.class);
    private final GoogleCalendarClient calendario = mock(GoogleCalendarClient.class);
    private final TokenCifrador cifrador = mock(TokenCifrador.class);
    private final List<Runnable> fila = new ArrayList<>();
    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();
    private GoogleCalendarConexao conexao;
    private GoogleCalendarSyncService service;

    @BeforeEach
    void setUp() {
        conexao = new GoogleCalendarConexao(UUID.randomUUID(), usuario, CAL, "cifrado", AGORA);
        service = novoService(ChaveGoogleTeste.properties(), fila::add);
        when(conexaoRepository.findByUsuarioId(usuario)).thenReturn(Optional.of(conexao));
        when(conexaoRepository.findById(conexao.getId())).thenReturn(Optional.of(conexao));
        when(conexaoRepository.travarPorId(conexao.getId())).thenReturn(Optional.of(conexao));
        when(conexaoRepository.adquirirLease(eq(conexao.getId()), any(), any())).thenReturn(1);
        when(cifrador.decifrar("cifrado")).thenReturn("refresh");
        when(oauth.renovarAccessToken("refresh")).thenReturn(AT);
        when(calendario.listarEventos(AT, CAL)).thenReturn(List.of());
        when(calendario.criarEvento(anyString(), anyString(), any(), any(), anyString())).thenReturn(true);
        when(calendario.atualizarEvento(anyString(), anyString(), any(), any(), anyString())).thenReturn(true);
        when(calendario.apagarEvento(anyString(), anyString(), any())).thenReturn(true);
    }

    private GoogleCalendarSyncService novoService(GoogleCalendarProperties props, Executor executor) {
        return new GoogleCalendarSyncService(props, conexaoRepository, eventoRepository, ocupacaoRepository, tarefaRepository, oauth,
                calendario, cifrador, executor, Clock.fixed(AGORA, ZoneOffset.UTC), meterRegistry,
                mock(PlatformTransactionManager.class));
    }

    private double falhas() {
        return meterRegistry.get("rotina.job.falhas").tag("job", "google-calendar-sync").counter().count();
    }

    private Tarefa tarefa(String titulo, Instant prazo) {
        return new Tarefa(UUID.randomUUID(), usuario, titulo, "", Prioridade.MEDIA, prazo, StatusTarefa.PENDENTE, 30,
                AGORA, AGORA);
    }

    private void elegiveis(Tarefa... tarefas) {
        when(tarefaRepository.findByUsuarioIdAndDeletedAtIsNullAndPrazoIsNotNullAndStatusIn(eq(usuario), any()))
                .thenReturn(List.of(tarefas));
    }

    private GoogleCalendarEvento vinculo(Tarefa t, LocalDate dia, String titulo) {
        return new GoogleCalendarEvento(t.getId(), conexao.getId(), dia, titulo, AGORA);
    }

    // ---------- feliz ----------

    @Test
    void tarefaElegivelDeveVirarEventoEVinculo() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis(t);

        service.sincronizar(usuario);

        verify(calendario).criarEvento(AT, CAL, t.getId(), DIA, "Pagar");
        verify(eventoRepository).save(any(GoogleCalendarEvento.class));
        verify(conexaoRepository).adquirirLease(conexao.getId(), AGORA, AGORA.plus(GoogleCalendarSyncService.LEASE));
        verify(conexaoRepository).liberarLease(conexao.getId());
    }

    @Test
    void mudarOPrazoDeveAtualizarOMesmoEvento() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis(t);
        when(eventoRepository.findByConexaoId(conexao.getId())).thenReturn(List.of(vinculo(t, DIA.minusDays(3), "Pagar")));
        when(calendario.listarEventos(AT, CAL)).thenReturn(List.of(new EventoGoogle(t.getId(), DIA.minusDays(3), "Pagar")));

        service.sincronizar(usuario);

        verify(calendario).atualizarEvento(AT, CAL, t.getId(), DIA, "Pagar");
        verify(calendario, never()).criarEvento(anyString(), anyString(), any(), any(), anyString());
        verify(eventoRepository).save(any(GoogleCalendarEvento.class));
    }

    @Test
    void concluirTarefaDeveApagarEventoEVinculo() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis();
        when(eventoRepository.findByConexaoId(conexao.getId())).thenReturn(List.of(vinculo(t, DIA, "Pagar")));
        when(calendario.listarEventos(AT, CAL)).thenReturn(List.of(new EventoGoogle(t.getId(), DIA, "Pagar")));

        service.sincronizar(usuario);

        verify(calendario).apagarEvento(AT, CAL, t.getId());
        verify(eventoRepository).deleteById(t.getId());
    }

    // ---------- anomalias ----------

    @Test
    void segundaRodadaSemMudancaNaoDeveFazerChamadaDeEscrita() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis(t);
        when(eventoRepository.findByConexaoId(conexao.getId())).thenReturn(List.of(vinculo(t, DIA, "Pagar")));
        when(calendario.listarEventos(AT, CAL)).thenReturn(List.of(new EventoGoogle(t.getId(), DIA, "Pagar")));

        service.sincronizar(usuario);

        verify(calendario, never()).criarEvento(anyString(), anyString(), any(), any(), anyString());
        verify(calendario, never()).atualizarEvento(anyString(), anyString(), any(), any(), anyString());
        verify(calendario, never()).apagarEvento(anyString(), anyString(), any());
        verify(eventoRepository, never()).save(any());
    }

    @Test
    void rodadaConcorrenteDoMesmoUsuarioDeveTerminarSemAgir() {
        when(conexaoRepository.adquirirLease(eq(conexao.getId()), any(), any())).thenReturn(0);

        service.sincronizar(usuario);

        verifyNoInteractions(oauth, calendario, tarefaRepository);
        verify(conexaoRepository, never()).liberarLease(any());
    }

    @Test
    void eventoApagadoNoGoogleDeveSerRecriado() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis(t);
        when(eventoRepository.findByConexaoId(conexao.getId())).thenReturn(List.of(vinculo(t, DIA, "Pagar")));
        when(calendario.atualizarEvento(AT, CAL, t.getId(), DIA, "Pagar")).thenReturn(false);

        service.sincronizar(usuario);

        verify(calendario).criarEvento(AT, CAL, t.getId(), DIA, "Pagar");
        verify(eventoRepository).save(any(GoogleCalendarEvento.class));
    }

    @Test
    void eventoMovidoNoGoogleDeveVoltarAoDiaCerto() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis(t);
        when(eventoRepository.findByConexaoId(conexao.getId())).thenReturn(List.of(vinculo(t, DIA, "Pagar")));
        when(calendario.listarEventos(AT, CAL)).thenReturn(List.of(new EventoGoogle(t.getId(), DIA.plusDays(5), "Pagar")));

        service.sincronizar(usuario);

        verify(calendario).atualizarEvento(AT, CAL, t.getId(), DIA, "Pagar");
    }

    @Test
    void eventoAlheioNoCalendarioNaoDeveSerTocado() {
        elegiveis();
        UUID alheio = UUID.randomUUID();
        when(calendario.listarEventos(AT, CAL)).thenReturn(List.of(new EventoGoogle(alheio, DIA, "De outro")));

        service.sincronizar(usuario);

        verify(calendario, never()).apagarEvento(anyString(), anyString(), any());
        verify(calendario, never()).atualizarEvento(anyString(), anyString(), any(), any(), anyString());
    }

    @Test
    void conflito409NaCriacaoDeveAtualizarSemDuplicarEGravarOVinculo() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis(t);
        when(calendario.criarEvento(AT, CAL, t.getId(), DIA, "Pagar")).thenReturn(false);

        service.sincronizar(usuario);

        verify(calendario).atualizarEvento(AT, CAL, t.getId(), DIA, "Pagar");
        verify(eventoRepository).save(any(GoogleCalendarEvento.class));
    }

    @Test
    void criarComConflitoEAtualizarSemEventoNaoDeveGravarVinculoEAsDemaisSeguem() {
        Tarefa a = tarefa("A", PRAZO);
        Tarefa b = tarefa("B", PRAZO.plusSeconds(60));
        elegiveis(a, b);
        when(calendario.criarEvento(AT, CAL, a.getId(), DIA, "A")).thenReturn(false);
        when(calendario.atualizarEvento(AT, CAL, a.getId(), DIA, "A")).thenReturn(false);

        assertThatCode(() -> service.sincronizar(usuario)).doesNotThrowAnyException();

        verify(calendario).criarEvento(AT, CAL, b.getId(), DIA, "B");
        verify(eventoRepository, org.mockito.Mockito.times(1)).save(any(GoogleCalendarEvento.class));
        verify(eventoRepository, never()).save(org.mockito.ArgumentMatchers.argThat(
                (GoogleCalendarEvento v) -> v.getTarefaId().equals(a.getId())));
        verify(conexaoRepository).liberarLease(conexao.getId());
    }

    @Test
    void atualizarComPutFalsoEConflitoNaCriacaoNaoDeveGravarVinculoEAsDemaisSeguem() {
        Tarefa a = tarefa("A", PRAZO);
        Tarefa b = tarefa("B", PRAZO.plusSeconds(60));
        elegiveis(a, b);
        when(eventoRepository.findByConexaoId(conexao.getId()))
                .thenReturn(List.of(vinculo(a, DIA.minusDays(1), "A"), vinculo(b, DIA.minusDays(1), "B")));
        when(calendario.listarEventos(AT, CAL)).thenReturn(List.of(
                new EventoGoogle(a.getId(), DIA.minusDays(1), "A"), new EventoGoogle(b.getId(), DIA.minusDays(1), "B")));
        when(calendario.atualizarEvento(AT, CAL, a.getId(), DIA, "A")).thenReturn(false);
        when(calendario.criarEvento(AT, CAL, a.getId(), DIA, "A")).thenReturn(false);

        assertThatCode(() -> service.sincronizar(usuario)).doesNotThrowAnyException();

        verify(calendario).atualizarEvento(AT, CAL, b.getId(), DIA, "B");
        verify(eventoRepository, org.mockito.Mockito.times(1)).save(any(GoogleCalendarEvento.class));
        verify(eventoRepository, never()).save(org.mockito.ArgumentMatchers.argThat(
                (GoogleCalendarEvento v) -> v.getTarefaId().equals(a.getId())));
    }

    @Test
    void semConexaoSemConfiguracaoOuRevogadaNaoDeveChamarOGoogle() {
        UUID outro = UUID.randomUUID();
        when(conexaoRepository.findByUsuarioId(outro)).thenReturn(Optional.empty());
        service.sincronizar(outro);

        conexao.revogar();
        service.sincronizar(usuario);

        novoService(new GoogleCalendarProperties("", "", "", "", "a", "b", "c", "d"), fila::add).sincronizar(usuario);

        verifyNoInteractions(oauth, calendario, tarefaRepository);
        verify(conexaoRepository, never()).adquirirLease(any(), any(), any());
    }

    // ---------- erros ----------

    @Test
    void acessoRevogadoDeveMarcarRevogadaELiberarALease() {
        when(oauth.renovarAccessToken("refresh")).thenThrow(new GoogleAcessoRevogadoException());

        service.sincronizar(usuario);

        assertThat(conexao.getSituacao()).isEqualTo(SituacaoConexaoGoogle.REVOGADA);
        verify(conexaoRepository).save(conexao);
        verify(conexaoRepository).liberarLease(conexao.getId());
        verifyNoInteractions(calendario);
        assertThat(falhas()).isZero();
    }

    @Test
    void googleIndisponivelDevePararARodadaMantendoAtivaEDeixandoOResto() {
        Tarefa a = tarefa("A", PRAZO);
        Tarefa b = tarefa("B", PRAZO.plusSeconds(60));
        elegiveis(a, b);
        when(calendario.criarEvento(AT, CAL, a.getId(), DIA, "A")).thenThrow(new GoogleIndisponivelException());

        assertThatCode(() -> service.sincronizar(usuario)).doesNotThrowAnyException();

        assertThat(conexao.getSituacao()).isEqualTo(SituacaoConexaoGoogle.ATIVA);
        verify(calendario, never()).criarEvento(AT, CAL, b.getId(), DIA, "B");
        verify(eventoRepository, never()).save(any());
        verify(conexaoRepository).liberarLease(conexao.getId());
        assertThat(falhas()).isZero();
    }

    @Test
    void calendarioNaoEncontradoDeveRecriarDescartarVinculosERefazer() {
        Tarefa t = tarefa("Pagar", PRAZO);
        elegiveis(t);
        when(calendario.listarEventos(AT, CAL)).thenThrow(new GoogleCalendarNaoEncontradoException());
        when(calendario.criarCalendario(AT)).thenReturn("cal-novo");
        when(calendario.listarEventos(AT, "cal-novo")).thenReturn(List.of());

        service.sincronizar(usuario);

        assertThat(conexao.getCalendarId()).isEqualTo("cal-novo");
        verify(conexaoRepository).atualizarCalendario(conexao.getId(), "cal-novo");
        verify(conexaoRepository, never()).save(any());
        verify(eventoRepository).deletarPorConexaoId(conexao.getId());
        verify(calendario).criarEvento(AT, "cal-novo", t.getId(), DIA, "Pagar");
    }

    @Test
    void calendarioSumindoDeNovoNaRefeicaoDevePropagarELiberarALease() {
        when(calendario.listarEventos(anyString(), anyString())).thenThrow(new GoogleCalendarNaoEncontradoException());
        when(calendario.criarCalendario(AT)).thenReturn("cal-novo");

        assertThatThrownBy(() -> service.sincronizar(usuario)).isInstanceOf(GoogleCalendarNaoEncontradoException.class);

        verify(conexaoRepository).liberarLease(conexao.getId());
    }

    @Test
    void falhaLocalEmUmaTarefaNaoDeveImpedirAsSeguintes() {
        Tarefa a = tarefa("A", PRAZO);
        Tarefa b = tarefa("B", PRAZO.plusSeconds(60));
        elegiveis(a, b);
        when(eventoRepository.save(any(GoogleCalendarEvento.class)))
                .thenThrow(new IllegalStateException("banco"))
                .thenAnswer(i -> i.getArgument(0));

        assertThatCode(() -> service.sincronizar(usuario)).doesNotThrowAnyException();

        verify(calendario).criarEvento(AT, CAL, b.getId(), DIA, "B");
        verify(eventoRepository, org.mockito.Mockito.times(2)).save(any(GoogleCalendarEvento.class));
        assertThat(falhas()).isEqualTo(1);
    }

    // ---------- agendamento (5.3) ----------

    @Test
    void agendarDeveSoEnfileirarSemChamarOGoogleNaThreadDeQuemChama() {
        service.agendar(usuario);

        assertThat(fila).hasSize(1);
        verifyNoInteractions(oauth, calendario);
        fila.getFirst().run();
        verify(oauth).renovarAccessToken("refresh");
    }

    @Test
    void agendarCargaInicialDeveUsarOMesmoCaminho() {
        service.agendarCargaInicial(usuario);

        assertThat(fila).hasSize(1);
    }

    @Test
    void excecaoNaTarefaAgendadaDeveSerCapturadaELogada() {
        doThrow(new IllegalStateException("x")).when(tarefaRepository)
                .findByUsuarioIdAndDeletedAtIsNullAndPrazoIsNotNullAndStatusIn(any(), any());
        service.agendar(usuario);

        assertThatCode(() -> fila.getFirst().run()).doesNotThrowAnyException();
        assertThat(falhas()).isEqualTo(1);
    }

    @Test
    void executorRecusandoATarefaNaoDevePropagar() {
        GoogleCalendarSyncService cheio = novoService(ChaveGoogleTeste.properties(), r -> {
            throw new RejectedExecutionException();
        });

        assertThatCode(() -> cheio.agendar(usuario)).doesNotThrowAnyException();
        assertThat(falhas()).isEqualTo(1);
    }

    // ---------- ocupação da agenda ----------

    private void descontoAtivo() {
        conexao.concederPermissaoAgenda();
        conexao.definirJanela(LocalTime.of(18, 0), LocalTime.of(23, 0));
    }

    private CompromissoGoogle reuniaoDeHoje() {
        return new CompromissoGoogle(Instant.parse("2026-12-01T22:00:00Z"), Instant.parse("2026-12-01T23:00:00Z"));
    }

    @Test
    void rodadaDeveSubstituirAOcupacaoDeHojeAos30DiasSeguintes() {
        descontoAtivo();
        when(calendario.listarCompromissos(eq(AT), any(), any())).thenReturn(List.of(reuniaoDeHoje()));

        service.sincronizar(usuario);

        verify(calendario).listarCompromissos(AT, Instant.parse("2026-12-01T03:00:00Z"),
                Instant.parse("2027-01-01T03:00:00Z"));
        verify(ocupacaoRepository).substituir(conexao.getId(), LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31), Map.of(LocalDate.of(2026, 12, 1), 60));
    }

    @Test
    void semPermissaoOuSemJanelaNaoDeveLerAAgenda() {
        service.sincronizar(usuario);
        conexao.concederPermissaoAgenda();
        service.sincronizar(usuario);

        verify(calendario, never()).listarCompromissos(anyString(), any(), any());
        verify(ocupacaoRepository, never()).substituir(any(), any(), any(), any());
    }

    @Test
    void falhaNaLeituraDeveManterAOcupacaoAnterior() {
        descontoAtivo();
        when(calendario.listarCompromissos(eq(AT), any(), any())).thenThrow(new GoogleIndisponivelException());

        assertThatCode(() -> service.sincronizar(usuario)).doesNotThrowAnyException();

        verify(ocupacaoRepository, never()).substituir(any(), any(), any(), any());
        verify(ocupacaoRepository, never()).deletarPorConexaoId(any());
        verify(conexaoRepository).liberarLease(conexao.getId());
    }

    @Test
    void acessoRevogadoDeveApagarAOcupacao() {
        descontoAtivo();
        when(calendario.listarCompromissos(eq(AT), any(), any())).thenThrow(new GoogleAcessoRevogadoException());

        service.sincronizar(usuario);

        assertThat(conexao.getSituacao()).isEqualTo(SituacaoConexaoGoogle.REVOGADA);
        verify(ocupacaoRepository).deletarPorConexaoId(conexao.getId());
    }

    @Test
    void janelaRemovidaDuranteALeituraNaoDeveGravarOcupacao() {
        descontoAtivo();
        when(calendario.listarCompromissos(eq(AT), any(), any())).thenAnswer(chamada -> {
            conexao.removerJanela();
            return List.of(reuniaoDeHoje());
        });

        service.sincronizar(usuario);

        verify(ocupacaoRepository, never()).substituir(any(), any(), any(), any());
    }
}
