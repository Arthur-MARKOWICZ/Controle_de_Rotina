package com.controlerotina.execucao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.habito.service.HabitoStreakService;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.ExecucaoBlocoConflitoException;
import com.controlerotina.shared.exception.ExecucaoJaConcluidaException;
import com.controlerotina.shared.exception.HabitoNaoEncontradoException;
import com.controlerotina.shared.exception.PlanoNaoExecutavelException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.xp.service.XpConcessaoService;

/** Rede de segurança da issue #213: fixa o comportamento atual antes da quebra do service. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ExecucaoServiceCaracterizacaoTest {

    private static final Instant AGORA = Instant.parse("2026-11-17T15:00:00Z");
    private static final LocalDate DIA = LocalDate.of(2026, 11, 17);
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID PLANO_ID = UUID.randomUUID();
    private static final UUID BLOCO_ID = UUID.randomUUID();
    private static final UUID TAREFA_ID = UUID.randomUUID();
    private static final UUID HABITO_ID = UUID.randomUUID();

    @Mock ExecucaoRepository execucaoRepository;
    @Mock BlocoPlanoRepository blocoPlanoRepository;
    @Mock PlanoRepository planoRepository;
    @Mock TarefaRepository tarefaRepository;
    @Mock HabitoRepository habitoRepository;
    @Mock ProjetoRepository projetoRepository;
    @Mock XpConcessaoService xpConcessaoService;
    @Mock HabitoStreakService habitoStreakService;
    @Mock EsperaService esperaService;

    private ExecucaoService service;

    @BeforeEach
    void setUp() {
        service = new ExecucaoService(execucaoRepository,
                org.mockito.Mockito.mock(com.controlerotina.execucao.repository.ExecucaoPausaRepository.class),
                blocoPlanoRepository, planoRepository,
                tarefaRepository, habitoRepository, projetoRepository, xpConcessaoService,
                habitoStreakService, esperaService,
                org.mockito.Mockito.mock(com.controlerotina.tarefa.service.TarefaRecorrenciaService.class),
                Clock.fixed(AGORA, ZoneOffset.UTC));
        when(esperaService.enriquecerTarefas(eq(USUARIO), any())).thenReturn(EsperasDeOrigem.vazio());
        when(execucaoRepository.save(any(Execucao.class))).thenAnswer(inv -> inv.getArgument(0));
        when(execucaoRepository.saveAndFlush(any(Execucao.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // ---- concluir tarefa direto

    @Test
    void deveRecusarBlocoDeOutraTarefaSemGravar() {
        Tarefa outra = tarefa(UUID.randomUUID(), StatusTarefa.PENDENTE, 60);

        assertThatThrownBy(() -> service.concluirTarefaDiretoNoBloco(USUARIO, blocoTarefa(), outra))
                .isInstanceOf(PlanoNaoExecutavelException.class);
        assertThatThrownBy(() -> service.concluirTarefaDiretoNoBloco(USUARIO, blocoHabito(), outra))
                .isInstanceOf(PlanoNaoExecutavelException.class);
        verifyNoInteractions(execucaoRepository, xpConcessaoService);
    }

    @Test
    void deveCriarConcluidaEFinalizarTarefaNoConcluirDireto() {
        Tarefa tarefa = tarefaPersistida(StatusTarefa.PENDENTE);
        planoDoUsuario(StatusPlano.TAREFA_AVULSA);
        somaPlanejada(60L);

        var resultado = service.concluirTarefaDiretoNoBloco(USUARIO, blocoTarefa(), tarefa);

        assertThat(resultado.execucao().getStatus()).isEqualTo(StatusExecucao.CONCLUIDO);
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.FINALIZADA);
        verify(xpConcessaoService).concederAoConcluir(
                USUARIO, resultado.execucao().getId(), 60, 60, tarefa);
    }

    @ParameterizedTest
    @EnumSource(value = StatusExecucao.class, names = {"ABORTADO", "NAO_INICIADO"})
    void deveReaproveitarExecucaoParadaNoConcluirDireto(StatusExecucao status) {
        Tarefa tarefa = tarefaPersistida(StatusTarefa.PENDENTE);
        planoDoUsuario(StatusPlano.TAREFA_AVULSA);
        Execucao existente = execucaoExistente(status, AGORA.minusSeconds(3600));
        somaPlanejada(30L);

        var resultado = service.concluirTarefaDiretoNoBloco(USUARIO, blocoTarefa(), tarefa);

        assertThat(resultado.execucao()).isSameAs(existente);
        assertThat(existente.getStatus()).isEqualTo(StatusExecucao.CONCLUIDO);
        assertThat(existente.getIniciadoEm()).isEqualTo(AGORA);
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.EM_PROGRESSO);
        verify(xpConcessaoService).concederAoConcluir(USUARIO, existente.getId(), 60, 30, tarefa);
    }

    @Test
    void deveUsarTimerQuandoConcluirDiretoEncontraExecucaoEmAndamento() {
        Tarefa tarefa = tarefaPersistida(StatusTarefa.EM_PROGRESSO);
        planoDoUsuario(StatusPlano.TAREFA_AVULSA);
        Execucao existente = execucaoExistente(StatusExecucao.EM_ANDAMENTO, AGORA.minusSeconds(600));

        service.concluirTarefaDiretoNoBloco(USUARIO, blocoTarefa(), tarefa);

        assertThat(existente.getStatus()).isEqualTo(StatusExecucao.CONCLUIDO);
        verify(xpConcessaoService).concederAoConcluir(USUARIO, existente.getId(), 10, 0, tarefa);
    }

    @Test
    void naoDeveConcluirDiretoDuasVezes() {
        planoDoUsuario(StatusPlano.TAREFA_AVULSA);
        execucaoExistente(StatusExecucao.CONCLUIDO, AGORA);

        assertThatThrownBy(() -> service.concluirTarefaDiretoNoBloco(
                USUARIO, blocoTarefa(), tarefa(TAREFA_ID, StatusTarefa.FINALIZADA, 60)))
                .isInstanceOf(ExecucaoJaConcluidaException.class);
        verifyNoInteractions(xpConcessaoService);
    }

    // ---- corrida no insert

    @Test
    void deveTraduzirViolacaoDaUniqueDoBlocoEmConflito() {
        planoDoUsuario(StatusPlano.TAREFA_AVULSA);
        falhaNoInsert(new DataIntegrityViolationException(
                "x", new RuntimeException("viola UK_EXECUCAO_BLOCO_PLANO")));

        assertThatThrownBy(() -> service.concluirTarefaDiretoNoBloco(
                USUARIO, blocoTarefa(), tarefa(TAREFA_ID, StatusTarefa.PENDENTE, 60)))
                .isInstanceOf(ExecucaoBlocoConflitoException.class);
        verifyNoInteractions(xpConcessaoService);
    }

    @Test
    void devePropagarOutraViolacaoDeIntegridade() {
        planoDoUsuario(StatusPlano.TAREFA_AVULSA);
        var outra = new DataIntegrityViolationException("fk_qualquer");
        falhaNoInsert(outra);
        blocoPersistido(blocoTarefa());

        assertThatThrownBy(() -> service.concluirTarefaDiretoNoBloco(
                USUARIO, blocoTarefa(), tarefa(TAREFA_ID, StatusTarefa.PENDENTE, 60)))
                .isSameAs(outra);
        assertThatThrownBy(() -> service.iniciar(USUARIO, BLOCO_ID)).isSameAs(outra);
    }

    @Test
    void deveTraduzirConflitoNoHabitoEPropagarOutraViolacao() {
        Habito habito = habito();
        falhaNoInsert(new DataIntegrityViolationException("uk_execucao_bloco_plano"));

        assertThatThrownBy(() -> service.concluirHabitoDiretoNoBloco(
                USUARIO, blocoHabito(), plano(StatusPlano.HABITO_AVULSO), habito, null))
                .isInstanceOf(ExecucaoBlocoConflitoException.class);

        var outra = new DataIntegrityViolationException("fk_qualquer");
        falhaNoInsert(outra);
        assertThatThrownBy(() -> service.concluirHabitoDiretoNoBloco(
                USUARIO, blocoHabito(), plano(StatusPlano.HABITO_AVULSO), habito, null))
                .isSameAs(outra);
        verifyNoInteractions(xpConcessaoService, habitoStreakService);
    }

    // ---- concluir hábito direto

    @Test
    void deveRecusarBlocoQueNaoEDoHabito() {
        assertThatThrownBy(() -> service.concluirHabitoDiretoNoBloco(
                USUARIO, blocoTarefa(), plano(StatusPlano.HABITO_AVULSO), habito(), 10))
                .isInstanceOf(PlanoNaoExecutavelException.class);
        verifyNoInteractions(execucaoRepository, xpConcessaoService);
    }

    @Test
    void deveUsarMinutosInformadosAoCriarConclusaoDeHabito() {
        Habito habito = habito();

        var resultado = service.concluirHabitoDiretoNoBloco(
                USUARIO, blocoHabito(), plano(StatusPlano.HABITO_AVULSO), habito, 20);

        assertThat(resultado.execucao().getMinutosInformados()).isEqualTo(20);
        verify(habitoStreakService).registrarCumprimento(habito, DIA, false);
        verify(xpConcessaoService).concederBlocoHabito(USUARIO, resultado.execucao().getId(), 20);
    }

    @Test
    void deveUsarDuracaoDoBlocoEMarcarRepeticaoAoReaproveitarExecucaoAbortada() {
        Habito habito = habito();
        Execucao existente = execucaoExistente(StatusExecucao.ABORTADO, AGORA.minusSeconds(60));
        when(execucaoRepository.existsCumprimentoHabitoNaData(HABITO_ID, DIA, StatusExecucao.CONCLUIDO))
                .thenReturn(true);

        service.concluirHabitoDiretoNoBloco(
                USUARIO, blocoHabito(), plano(StatusPlano.HABITO_AVULSO), habito, null);

        assertThat(existente.getStatus()).isEqualTo(StatusExecucao.CONCLUIDO);
        verify(habitoStreakService).registrarCumprimento(habito, DIA, true);
        verify(xpConcessaoService).concederBlocoHabito(USUARIO, existente.getId(), 30);
    }

    @Test
    void deveIgnorarMinutosInformadosQuandoHaTimerRodando() {
        Habito habito = habito();
        Execucao existente = execucaoExistente(StatusExecucao.EM_ANDAMENTO, AGORA.minusSeconds(300));
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));

        service.concluirHabitoDiretoNoBloco(
                USUARIO, blocoHabito(), plano(StatusPlano.HABITO_AVULSO), habito, 25);

        assertThat(existente.getMinutosInformados()).isNull();
        verify(xpConcessaoService).concederBlocoHabito(USUARIO, existente.getId(), 5);
    }

    @Test
    void naoDeveConcluirHabitoDuasVezes() {
        execucaoExistente(StatusExecucao.CONCLUIDO, AGORA);

        assertThatThrownBy(() -> service.concluirHabitoDiretoNoBloco(
                USUARIO, blocoHabito(), plano(StatusPlano.HABITO_AVULSO), habito(), null))
                .isInstanceOf(ExecucaoJaConcluidaException.class);
        verify(execucaoRepository, never()).save(any());
        verifyNoInteractions(xpConcessaoService, habitoStreakService);
    }

    // ---- plano executável

    @ParameterizedTest
    @EnumSource(value = StatusPlano.class, names = {"RASCUNHO", "TAREFA_AVULSA"})
    void deveRecusarIniciarBlocoDeHabitoEmPlanoIncompativel(StatusPlano status) {
        blocoPersistido(blocoHabito());
        planoDoUsuario(status);

        assertThatThrownBy(() -> service.iniciar(USUARIO, BLOCO_ID))
                .isInstanceOf(PlanoNaoExecutavelException.class);
        verifyNoInteractions(execucaoRepository);
    }

    @Test
    void deveRecusarAprovadoSemCorrenteNoDia() {
        blocoPersistido(blocoTarefa());
        planoDoUsuario(StatusPlano.APROVADO);

        assertThatThrownBy(() -> service.iniciar(USUARIO, BLOCO_ID))
                .isInstanceOf(PlanoNaoExecutavelException.class);
        verifyNoInteractions(execucaoRepository);
    }

    // ---- leitura

    @Test
    void deveListarHabitoEFalharQuandoOrigemSumiu() {
        planoCorrente();
        when(blocoPlanoRepository.findByPlanoIdOrderByOrdemAsc(PLANO_ID)).thenReturn(List.of(blocoHabito()));
        when(habitoRepository.findAllById(Set.of(HABITO_ID))).thenReturn(List.of(habito()), List.of());

        var resposta = service.listar(USUARIO, DIA);

        assertThat(resposta.itens()).singleElement().satisfies(item -> {
            assertThat(item.habitoResumo()).isNotNull();
            assertThat(item.tarefaResumo()).isNull();
        });
        assertThatThrownBy(() -> service.listar(USUARIO, DIA)).isInstanceOf(HabitoNaoEncontradoException.class);

        when(blocoPlanoRepository.findByPlanoIdOrderByOrdemAsc(PLANO_ID)).thenReturn(List.of(blocoTarefa()));
        assertThatThrownBy(() -> service.listar(USUARIO, DIA)).isInstanceOf(TarefaNaoEncontradaException.class);
    }

    @Test
    void deveListarVazioQuandoAprovadoNaoTemBlocos() {
        planoCorrente();

        var resposta = service.listar(USUARIO, null);

        assertThat(resposta.planoAprovado()).isNotNull();
        assertThat(resposta.itens()).isEmpty();
    }

    @Test
    void deveIgnorarExecucaoSemBlocoAoBuscarAtiva() {
        when(execucaoRepository.findByUsuarioIdAndStatusOrderByIniciadoEmDesc(
                USUARIO, StatusExecucao.EM_ANDAMENTO))
                .thenReturn(List.of(Execucao.iniciarNova(UUID.randomUUID(), USUARIO, BLOCO_ID, AGORA)));

        assertThat(service.buscarAtiva(USUARIO)).isEmpty();
    }

    // ---- fronteira transacional

    @Test
    void deveManterAsFronteirasTransacionais() {
        Map<String, Boolean> readOnly = Arrays.stream(ExecucaoService.class.getMethods())
                .filter(m -> m.isAnnotationPresent(Transactional.class))
                .collect(Collectors.toMap(
                        m -> m.getName() + "/" + m.getParameterCount(),
                        m -> m.getAnnotation(Transactional.class).readOnly()));

        assertThat(readOnly).containsExactlyInAnyOrderEntriesOf(Map.ofEntries(
                Map.entry("iniciar/2", false),
                Map.entry("iniciarOuRetomar/2", false),
                Map.entry("abortar/2", false),
                Map.entry("concluir/2", false),
                Map.entry("concluirTarefaDiretoNoBloco/3", false),
                Map.entry("concluirHabitoDiretoNoBloco/5", false),
                Map.entry("listar/2", true),
                Map.entry("buscarAtiva/1", true),
                Map.entry("pausar/2", false),
                Map.entry("retomar/2", false),
                Map.entry("paraResposta/1", true),
                Map.entry("paraResposta/2", true)));
    }

    // ---- apoio

    private static BlocoPlano blocoTarefa() {
        return new BlocoPlano(BLOCO_ID, PLANO_ID, TAREFA_ID, 60, 1, AGORA, AGORA);
    }

    private static BlocoPlano blocoHabito() {
        return new BlocoPlano(BLOCO_ID, PLANO_ID, null, HABITO_ID, 30, 1, AGORA, AGORA);
    }

    private static Plano plano(StatusPlano status) {
        return new Plano(PLANO_ID, USUARIO, DIA, 1, status, false, null, null, AGORA, AGORA, AGORA);
    }

    private static Tarefa tarefa(UUID id, StatusTarefa status, int duracao) {
        return new Tarefa(id, USUARIO, "T", "d", Prioridade.MEDIA, AGORA, status, duracao, AGORA, AGORA);
    }

    private static Habito habito() {
        return new Habito(HABITO_ID, USUARIO, "H", "d", 30, Set.of(DiaSemana.TERCA), LocalTime.NOON,
                StatusHabito.ATIVO, 0, 0, AGORA, AGORA);
    }

    private Tarefa tarefaPersistida(StatusTarefa status) {
        Tarefa tarefa = tarefa(TAREFA_ID, status, 60);
        when(tarefaRepository.findByIdAndUsuarioId(TAREFA_ID, USUARIO)).thenReturn(Optional.of(tarefa));
        when(tarefaRepository.save(tarefa)).thenReturn(tarefa);
        return tarefa;
    }

    private void somaPlanejada(long minutos) {
        when(execucaoRepository.somarDuracaoMinutosPorTarefaEStatus(
                TAREFA_ID, USUARIO, StatusExecucao.CONCLUIDO)).thenReturn(minutos);
    }

    private void planoDoUsuario(StatusPlano status) {
        when(planoRepository.findByIdAndUsuarioId(PLANO_ID, USUARIO)).thenReturn(Optional.of(plano(status)));
    }

    private void planoCorrente() {
        when(planoRepository.findFirstByUsuarioIdAndDataAndStatusInOrderByVersaoDesc(eq(USUARIO), eq(DIA), any()))
                .thenReturn(Optional.of(plano(StatusPlano.APROVADO)));
    }

    private void blocoPersistido(BlocoPlano bloco) {
        when(blocoPlanoRepository.findById(BLOCO_ID)).thenReturn(Optional.of(bloco));
    }

    private Execucao execucaoExistente(StatusExecucao status, Instant iniciadoEm) {
        Execucao execucao = new Execucao(UUID.randomUUID(), USUARIO, BLOCO_ID, status, iniciadoEm,
                status == StatusExecucao.CONCLUIDO ? AGORA : null, null, AGORA, AGORA);
        when(execucaoRepository.findByBlocoPlanoId(BLOCO_ID)).thenReturn(Optional.of(execucao));
        return execucao;
    }

    private void falhaNoInsert(DataIntegrityViolationException ex) {
        org.mockito.Mockito.doThrow(ex).when(execucaoRepository).saveAndFlush(any(Execucao.class));
    }
}
