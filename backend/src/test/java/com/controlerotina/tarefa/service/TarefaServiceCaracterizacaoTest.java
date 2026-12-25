package com.controlerotina.tarefa.service;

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
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.decidir.repository.ItemDecidirRepository;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.planner.service.PropostaGeracaoService;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.AtrasadaComPrazoFuturoException;
import com.controlerotina.shared.exception.ReordenacaoInvalidaException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tag.dto.TagResumoResponse;
import com.controlerotina.tag.service.TagVinculoService;
import com.controlerotina.tarefa.dto.AtualizarTarefaRequest;
import com.controlerotina.tarefa.dto.TarefaFiltro;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

/** Rede de segurança da issue #213: fixa o comportamento atual antes da quebra do service. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TarefaServiceCaracterizacaoTest {

    private static final Instant AGORA = Instant.parse("2026-11-17T15:00:00Z");
    private static final Instant PASSADO = AGORA.minusSeconds(86_400);
    private static final Instant FUTURO = AGORA.plusSeconds(86_400);
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID PAI_ID = UUID.randomUUID();

    @Mock TarefaRepository tarefaRepository;
    @Mock ProjetoRepository projetoRepository;
    @Mock PropostaGeracaoService propostaGeracaoService;
    @Mock ExecucaoRepository execucaoRepository;
    @Mock TagVinculoService tagVinculoService;
    @Mock ObjetivoVinculoService objetivoVinculoService;
    @Mock ItemDecidirRepository itemDecidirRepository;
    @Mock EsperaService esperaService;

    private TarefaService service;

    @BeforeEach
    void setUp() {
        service = new TarefaService(tarefaRepository, projetoRepository, propostaGeracaoService,
                execucaoRepository, tagVinculoService, objetivoVinculoService, itemDecidirRepository,
                esperaService, org.mockito.Mockito.mock(TarefaRecorrenciaService.class), Clock.fixed(AGORA, ZoneOffset.UTC), e -> { });
        when(esperaService.enriquecerTarefas(eq(USUARIO), any())).thenReturn(EsperasDeOrigem.vazio());
    }

    @Test
    void deveOrdenarPorQuantidadeDeTagsECalcularRestanteNaListagem() {
        Tarefa umaTag = persistida(StatusTarefa.PENDENTE, PASSADO);
        Tarefa duasTags = persistida(StatusTarefa.PENDENTE, PASSADO);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        pagina(umaTag, duasTags);
        when(tagVinculoService.mapearTagsPorTarefa(any())).thenReturn(Map.of(
                umaTag.getId(), List.of(tag(a)),
                duasTags.getId(), List.of(tag(a), tag(b))));
        List<Object[]> feitos = new ArrayList<>();
        feitos.add(new Object[] {umaTag.getId(), 100L});
        when(execucaoRepository.somarDuracaoMinutosPorTarefasEStatus(
                any(), eq(USUARIO), eq(StatusExecucao.CONCLUIDO))).thenReturn(feitos);

        var conteudo = service.listar(USUARIO, filtro(List.of(a, b), null), PageRequest.of(0, 20)).getContent();

        assertThat(conteudo).extracting(TarefaResponse::id)
                .containsExactly(duasTags.getId(), umaTag.getId());
        assertThat(conteudo).extracting(TarefaResponse::tagMatchScore).containsExactly(2, 1);
        assertThat(conteudo.get(1).restanteMinutos()).isZero();
        assertThat(conteudo.get(0).restanteMinutos()).isEqualTo(60);
    }

    @Test
    void deveResolverBloqueadasSobreOFiltroBaseAntesDePaginar() {
        Tarefa candidata = persistida(StatusTarefa.PENDENTE, PASSADO);
        when(tarefaRepository.findAll(any(Specification.class))).thenReturn(List.of(candidata), List.of());
        pagina();

        service.listar(USUARIO, filtro(null, true), PageRequest.of(0, 20));
        service.listar(USUARIO, filtro(null, false), PageRequest.of(0, 20));

        // sem candidatas o EsperaService não é consultado
        verify(esperaService).idsTarefasBloqueadas(USUARIO, List.of(candidata));
    }

    @Test
    void deveVoltarAtrasadaParaPendenteAoAdiarPrazo() {
        Tarefa tarefa = persistida(StatusTarefa.ATRASADA, PASSADO);

        service.atualizar(USUARIO, tarefa.getId(), patch(FUTURO, null));

        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
    }

    @Test
    void naoDeveGravarAtrasadaComPrazoFuturo() {
        Tarefa tarefa = persistida(StatusTarefa.PENDENTE, FUTURO);

        assertThatThrownBy(() -> service.atualizar(USUARIO, tarefa.getId(), patch(null, StatusTarefa.ATRASADA)))
                .isInstanceOf(AtrasadaComPrazoFuturoException.class);
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
    }

    @Test
    void deveReabrirPaiFinalizadoAoReabrirFilho() {
        Tarefa pai = pai(StatusTarefa.FINALIZADA);
        Tarefa filho = filho(StatusTarefa.FINALIZADA);

        service.atualizar(USUARIO, filho.getId(), patch(null, StatusTarefa.EM_PROGRESSO));

        assertThat(pai.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
    }

    @Test
    void naoDeveMexerNoPaiAoCancelarFilho() {
        Tarefa pai = pai(StatusTarefa.FINALIZADA);
        Tarefa filho = filho(StatusTarefa.PENDENTE);

        service.atualizar(USUARIO, filho.getId(), patch(null, StatusTarefa.CANCELADA));

        assertThat(pai.getStatus()).isEqualTo(StatusTarefa.FINALIZADA);
    }

    @Test
    void naoDeveFinalizarPaiExcluidoQuandoUltimoFilhoFinaliza() {
        Tarefa pai = pai(StatusTarefa.PENDENTE);
        pai.softDelete(PASSADO);
        Tarefa filho = filho(StatusTarefa.PENDENTE);

        service.atualizar(USUARIO, filho.getId(), patch(null, StatusTarefa.FINALIZADA));

        assertThat(pai.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
    }

    @Test
    void deveRestaurarPaiJuntoComOFilhoERecomputarDuracao() {
        Tarefa pai = pai(StatusTarefa.PENDENTE);
        pai.softDelete(PASSADO);
        Tarefa filho = filho(StatusTarefa.PENDENTE);
        filho.softDelete(PASSADO);
        when(tarefaRepository.somarDuracaoFilhosNaoDeletados(PAI_ID)).thenReturn(90L);

        service.restaurar(USUARIO, filho.getId());

        assertThat(pai.getDeletedAt()).isNull();
        assertThat(filho.getDeletedAt()).isNull();
        assertThat(pai.getDuracaoMinutos()).isEqualTo(90);
    }

    @Test
    void naoDeveRestaurarTarefaAtivaNemExcluirDuasVezes() {
        Tarefa ativa = persistida(StatusTarefa.PENDENTE, FUTURO);
        Tarefa excluida = persistida(StatusTarefa.PENDENTE, FUTURO);
        excluida.softDelete(PASSADO);

        assertThatThrownBy(() -> service.restaurar(USUARIO, ativa.getId()))
                .isInstanceOf(TarefaNaoEncontradaException.class);
        assertThatThrownBy(() -> service.excluir(USUARIO, excluida.getId()))
                .isInstanceOf(TarefaNaoEncontradaException.class);
        assertThat(excluida.getDeletedAt()).isEqualTo(PASSADO);
        verifyNoInteractions(itemDecidirRepository);
    }

    @Test
    void naoDeveReordenarMisturandoExcluidasEAtivas() {
        Tarefa ativa = persistida(StatusTarefa.PENDENTE, FUTURO);
        Tarefa excluida = persistida(StatusTarefa.PENDENTE, FUTURO);
        excluida.softDelete(PASSADO);
        List<UUID> ids = List.of(ativa.getId(), excluida.getId());
        when(tarefaRepository.findAllById(ids)).thenReturn(List.of(ativa, excluida));

        assertThatThrownBy(() -> service.reordenar(USUARIO, ids))
                .isInstanceOf(ReordenacaoInvalidaException.class);
        verify(tarefaRepository, never()).saveAll(any());
    }

    @Test
    void deveManterAsFronteirasTransacionais() {
        Map<String, Boolean> readOnly = Arrays.stream(TarefaService.class.getMethods())
                .filter(m -> m.isAnnotationPresent(Transactional.class))
                .collect(Collectors.toMap(
                        java.lang.reflect.Method::getName,
                        m -> m.getAnnotation(Transactional.class).readOnly()));

        assertThat(readOnly).containsExactlyInAnyOrderEntriesOf(Map.of(
                "criar", false,
                "criarImportada", false,
                "listar", true,
                "listarIdsDoFiltro", true,
                "buscarPorId", true,
                "atualizar", false,
                "excluir", false,
                "restaurar", false,
                "reordenar", false,
                "processarAtrasos", false));
    }

    // ---- apoio

    private Tarefa persistida(StatusTarefa status, Instant prazo) {
        Tarefa tarefa = new Tarefa(UUID.randomUUID(), USUARIO, "T", "d", Prioridade.MEDIA, prazo,
                status, 60, PASSADO, PASSADO);
        when(tarefaRepository.findByIdAndUsuarioId(tarefa.getId(), USUARIO)).thenReturn(Optional.of(tarefa));
        return tarefa;
    }

    private Tarefa pai(StatusTarefa status) {
        Tarefa pai = new Tarefa(PAI_ID, USUARIO, "Pai", "d", Prioridade.MEDIA, FUTURO,
                status, 60, PASSADO, PASSADO);
        when(tarefaRepository.findById(PAI_ID)).thenReturn(Optional.of(pai));
        return pai;
    }

    private Tarefa filho(StatusTarefa status) {
        Tarefa filho = persistida(status, FUTURO);
        filho.definirParentId(PAI_ID);
        return filho;
    }

    private void pagina(Tarefa... tarefas) {
        when(tarefaRepository.findAll(any(Specification.class), eq(PageRequest.of(0, 20))))
                .thenReturn(new PageImpl<>(List.of(tarefas)));
    }

    private static TagResumoResponse tag(UUID id) {
        return new TagResumoResponse(id, "tag", "#000000");
    }

    private static TarefaFiltro filtro(List<UUID> tagIds, Boolean bloqueada) {
        return new TarefaFiltro(null, null, null, null, null, null, null, null, null, null,
                false, false, null, tagIds, null, false, false, false, false, bloqueada);
    }

    private static AtualizarTarefaRequest patch(Instant prazo, StatusTarefa status) {
        return new AtualizarTarefaRequest(
                null, null, null, prazo, status, null, null, false, null, false, null, false,
                null, false, null, null);
    }
}
