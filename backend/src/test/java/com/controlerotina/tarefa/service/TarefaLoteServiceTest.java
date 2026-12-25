package com.controlerotina.tarefa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.controlerotina.shared.exception.LoteTarefasInvalidoException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.dto.AcaoTarefaLote;
import com.controlerotina.tarefa.dto.AcoesTarefasLoteRequest;
import com.controlerotina.tarefa.dto.AcoesTarefasLoteResponse;
import com.controlerotina.tarefa.dto.PreviaExclusaoLoteRequest;
import com.controlerotina.tarefa.dto.PreviaExclusaoLoteResponse;
import com.controlerotina.tarefa.dto.TarefaLoteFiltroRequest;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.tarefa.service.TarefaLoteItemService.ResultadoItem;

class TarefaLoteServiceTest {

    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID T1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID T2 = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private TarefaService tarefaService;
    private TarefaLoteItemService itemService;
    private TarefaRepository tarefaRepository;
    private TarefaLoteService service;

    @BeforeEach
    void setUp() {
        tarefaService = mock(TarefaService.class);
        itemService = mock(TarefaLoteItemService.class);
        tarefaRepository = mock(TarefaRepository.class);
        service = new TarefaLoteService(tarefaService, itemService, tarefaRepository);
    }

    @Test
    void deveAplicarAcaoNasTarefasValidas() {
        when(itemService.aplicar(eq(USUARIO), eq(T1), any())).thenReturn(ResultadoItem.ok(T1, "Um"));
        when(itemService.aplicar(eq(USUARIO), eq(T2), any())).thenReturn(ResultadoItem.ok(T2, "Dois"));

        AcoesTarefasLoteResponse resposta = service.aplicar(USUARIO, pedidoIds(AcaoTarefaLote.ALTERAR_PRAZO, List.of(T1, T2)));

        assertThat(resposta.aplicadas()).hasSize(2);
        assertThat(resposta.falhas()).isEmpty();
    }

    @Test
    void deveRegistrarFalhaParcialSemAbortarOLote() {
        when(itemService.aplicar(eq(USUARIO), eq(T1), any())).thenReturn(ResultadoItem.ok(T1, "Um"));
        when(itemService.aplicar(eq(USUARIO), eq(T2), any())).thenThrow(new TarefaNaoEncontradaException());
        when(tarefaRepository.findByIdAndUsuarioId(T2, USUARIO)).thenReturn(Optional.empty());

        AcoesTarefasLoteResponse resposta = service.aplicar(USUARIO, pedidoIds(AcaoTarefaLote.EXCLUIR, List.of(T1, T2)));

        assertThat(resposta.aplicadas()).extracting(a -> a.id()).containsExactly(T1);
        assertThat(resposta.falhas()).hasSize(1);
        assertThat(resposta.falhas().get(0).motivo()).contains("Tarefa não encontrada");
    }

    @Test
    void deveResolverIdsPeloFiltro() {
        TarefaLoteFiltroRequest filtroPedido = filtroVazio();
        when(tarefaService.listarIdsDoFiltro(eq(USUARIO), any())).thenReturn(List.of(T1));
        when(itemService.aplicar(eq(USUARIO), eq(T1), any())).thenReturn(ResultadoItem.ok(T1, "Um"));

        AcoesTarefasLoteResponse resposta = service.aplicar(
                USUARIO,
                new AcoesTarefasLoteRequest(
                        AcaoTarefaLote.CONCLUIR, null, filtroPedido, null, null, null, null, null));

        assertThat(resposta.aplicadas()).hasSize(1);
        assertThat(resposta.xpTotal()).isEqualTo(0);
    }

    @Test
    void deveSomarXpDaConclusao() {
        when(itemService.aplicar(eq(USUARIO), eq(T1), any())).thenReturn(ResultadoItem.okComXp(T1, "Um", 12));

        AcoesTarefasLoteResponse resposta = service.aplicar(
                USUARIO, pedidoIds(AcaoTarefaLote.CONCLUIR, List.of(T1)));

        assertThat(resposta.xpTotal()).isEqualTo(12);
    }

    @Test
    void deveTratarFilhaJaExcluidaPelaCascataComoAplicada() {
        Tarefa pai = mock(Tarefa.class);
        Tarefa filha = mock(Tarefa.class);
        when(pai.getId()).thenReturn(T1);
        when(pai.getParentId()).thenReturn(null);
        when(filha.getId()).thenReturn(T2);
        when(filha.getParentId()).thenReturn(T1);
        when(filha.getTitulo()).thenReturn("Filha");
        when(tarefaRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any())).thenReturn(List.of(pai, filha));
        when(tarefaRepository.findByIdAndUsuarioId(T2, USUARIO)).thenReturn(Optional.of(filha));
        when(itemService.aplicar(eq(USUARIO), eq(T1), any()))
                .thenReturn(ResultadoItem.excluido(T1, "Pai", List.of(T1, T2)));

        AcoesTarefasLoteResponse resposta = service.aplicar(
                USUARIO, pedidoIds(AcaoTarefaLote.EXCLUIR, List.of(T2, T1)));

        assertThat(resposta.falhas()).isEmpty();
        assertThat(resposta.idsExcluidos()).contains(T1, T2);
        verify(itemService, never()).aplicar(eq(USUARIO), eq(T2), any());
    }

    @Test
    void deveTratarFilhaJaRestauradaPelaCascataComoAplicada() {
        Tarefa pai = mock(Tarefa.class);
        Tarefa filha = mock(Tarefa.class);
        when(pai.getId()).thenReturn(T1);
        when(pai.getParentId()).thenReturn(null);
        when(filha.getId()).thenReturn(T2);
        when(filha.getParentId()).thenReturn(T1);
        when(filha.getTitulo()).thenReturn("Filha");
        when(tarefaRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any())).thenReturn(List.of(pai, filha));
        when(tarefaRepository.findByIdAndUsuarioId(T2, USUARIO)).thenReturn(Optional.of(filha));
        when(itemService.aplicar(eq(USUARIO), eq(T1), any()))
                .thenReturn(ResultadoItem.restaurado(T1, "Pai", List.of(T1, T2)));

        AcoesTarefasLoteResponse resposta = service.aplicar(
                USUARIO, pedidoIds(AcaoTarefaLote.RESTAURAR, List.of(T2, T1)));

        assertThat(resposta.falhas()).isEmpty();
        assertThat(resposta.aplicadas()).extracting(a -> a.id()).containsExactly(T1, T2);
        verify(itemService, never()).aplicar(eq(USUARIO), eq(T2), any());
    }

    @Test
    void naoDeveMascararExclusaoDeTarefaJaExcluidaAntesDoLote() {
        Tarefa jaExcluida = mock(Tarefa.class);
        when(jaExcluida.getId()).thenReturn(T1);
        when(jaExcluida.getParentId()).thenReturn(null);
        when(jaExcluida.getDeletedAt()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
        when(jaExcluida.getTitulo()).thenReturn("JaExc");
        when(tarefaRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any())).thenReturn(List.of(jaExcluida));
        when(tarefaRepository.findByIdAndUsuarioId(T1, USUARIO)).thenReturn(Optional.of(jaExcluida));
        when(itemService.aplicar(eq(USUARIO), eq(T1), any())).thenThrow(new TarefaNaoEncontradaException());

        AcoesTarefasLoteResponse resposta = service.aplicar(
                USUARIO, pedidoIds(AcaoTarefaLote.EXCLUIR, List.of(T1)));

        assertThat(resposta.aplicadas()).isEmpty();
        assertThat(resposta.idsExcluidos()).isEmpty();
        assertThat(resposta.falhas()).hasSize(1);
        assertThat(resposta.falhas().get(0).motivo()).contains("Tarefa não encontrada");
    }

    @Test
    void naoDeveMascararRestauracaoDeTarefaJaAtiva() {
        Tarefa ativa = mock(Tarefa.class);
        when(ativa.getId()).thenReturn(T1);
        when(ativa.getParentId()).thenReturn(null);
        when(ativa.getDeletedAt()).thenReturn(null);
        when(ativa.getTitulo()).thenReturn("Ativa");
        when(tarefaRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any())).thenReturn(List.of(ativa));
        when(tarefaRepository.findByIdAndUsuarioId(T1, USUARIO)).thenReturn(Optional.of(ativa));
        when(itemService.aplicar(eq(USUARIO), eq(T1), any())).thenThrow(new TarefaNaoEncontradaException());

        AcoesTarefasLoteResponse resposta = service.aplicar(
                USUARIO, pedidoIds(AcaoTarefaLote.RESTAURAR, List.of(T1)));

        assertThat(resposta.aplicadas()).isEmpty();
        assertThat(resposta.falhas()).hasSize(1);
        assertThat(resposta.falhas().get(0).motivo()).contains("Tarefa não encontrada");
    }

    @Test
    void naoDeveAceitarIdNulo() {
        List<UUID> ids = new ArrayList<>();
        ids.add(T1);
        ids.add(null);

        assertThatThrownBy(() -> service.aplicar(USUARIO, pedidoIds(AcaoTarefaLote.EXCLUIR, ids)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarTagIdNulo() {
        List<UUID> tags = new ArrayList<>();
        tags.add(null);

        assertThatThrownBy(() -> service.aplicar(
                USUARIO,
                new AcoesTarefasLoteRequest(
                        AcaoTarefaLote.REMOVER_TAGS, List.of(T1), null, null, null, null, null, tags)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarPedidoSemSelecao() {
        assertThatThrownBy(() -> service.aplicar(
                USUARIO,
                new AcoesTarefasLoteRequest(
                        AcaoTarefaLote.EXCLUIR, null, null, null, null, null, null, null)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarIdsEFiltroJuntos() {
        assertThatThrownBy(() -> service.aplicar(
                USUARIO,
                new AcoesTarefasLoteRequest(
                        AcaoTarefaLote.EXCLUIR, List.of(T1), filtroVazio(), null, null, null, null, null)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarPrazoESemPrazoJuntos() {
        assertThatThrownBy(() -> service.aplicar(
                USUARIO,
                new AcoesTarefasLoteRequest(
                        AcaoTarefaLote.ALTERAR_PRAZO,
                        List.of(T1),
                        null,
                        Instant.parse("2030-01-01T00:00:00Z"),
                        true,
                        null,
                        null,
                        null)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarTagsVazias() {
        assertThatThrownBy(() -> service.aplicar(
                USUARIO,
                new AcoesTarefasLoteRequest(
                        AcaoTarefaLote.ADICIONAR_TAGS, List.of(T1), null, null, null, null, null, List.of())))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void deveContarPaiEFilhaAtivaNaPrevia() {
        Tarefa pai = mock(Tarefa.class);
        when(pai.getId()).thenReturn(T1);
        when(pai.getParentId()).thenReturn(null);
        when(pai.getDeletedAt()).thenReturn(null);
        Tarefa filha = mock(Tarefa.class);
        when(filha.getId()).thenReturn(T2);
        when(filha.getUsuarioId()).thenReturn(USUARIO);
        when(tarefaRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any())).thenReturn(List.of(pai));
        when(tarefaRepository.findByParentIdInAndDeletedAtIsNull(any())).thenReturn(List.of(filha));

        PreviaExclusaoLoteResponse resposta = service.previaExclusao(
                USUARIO, new PreviaExclusaoLoteRequest(List.of(T1), null));

        assertThat(resposta.totalAfetadas()).isEqualTo(2);
    }

    @Test
    void naoDeveContarTarefaJaExcluidaNaPrevia() {
        Tarefa jaExcluida = mock(Tarefa.class);
        when(jaExcluida.getDeletedAt()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
        when(tarefaRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any())).thenReturn(List.of(jaExcluida));

        PreviaExclusaoLoteResponse resposta = service.previaExclusao(
                USUARIO, new PreviaExclusaoLoteRequest(List.of(T1), null));

        assertThat(resposta.totalAfetadas()).isZero();
    }

    @Test
    void naoDeveAceitarPreviaSemSelecao() {
        assertThatThrownBy(() -> service.previaExclusao(USUARIO, new PreviaExclusaoLoteRequest(null, null)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarPreviaComIdsEFiltro() {
        assertThatThrownBy(() -> service.previaExclusao(
                USUARIO, new PreviaExclusaoLoteRequest(List.of(T1), filtroVazio())))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarIdNuloNaPrevia() {
        List<UUID> ids = new ArrayList<>();
        ids.add(null);
        assertThatThrownBy(() -> service.previaExclusao(USUARIO, new PreviaExclusaoLoteRequest(ids, null)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    @Test
    void naoDeveAceitarFiltroAcimaDoLimite() {
        TarefaLoteFiltroRequest filtro = filtroVazio();
        when(tarefaService.listarIdsDoFiltro(eq(USUARIO), any()))
                .thenReturn(java.util.Collections.nCopies(501, T1));

        assertThatThrownBy(() -> service.aplicar(
                USUARIO,
                new AcoesTarefasLoteRequest(
                        AcaoTarefaLote.EXCLUIR, null, filtro, null, null, null, null, null)))
                .isInstanceOf(LoteTarefasInvalidoException.class);
    }

    private static AcoesTarefasLoteRequest pedidoIds(AcaoTarefaLote acao, List<UUID> ids) {
        Instant prazo = acao == AcaoTarefaLote.ALTERAR_PRAZO ? Instant.parse("2030-01-01T00:00:00Z") : null;
        return new AcoesTarefasLoteRequest(acao, ids, null, prazo, null, null, null, null);
    }

    private static TarefaLoteFiltroRequest filtroVazio() {
        return new TarefaLoteFiltroRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null);
    }
}
