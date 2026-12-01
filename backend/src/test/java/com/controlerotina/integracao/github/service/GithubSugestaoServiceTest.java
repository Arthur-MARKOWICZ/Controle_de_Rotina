package com.controlerotina.integracao.github.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.integracao.github.dto.AceitarSugestaoRequest;
import com.controlerotina.integracao.github.dto.GithubSugestaoResponse;
import com.controlerotina.integracao.github.entity.GithubSugestao;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;
import com.controlerotina.integracao.github.repository.GithubSugestaoRepository;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubSugestaoJaProcessadaException;
import com.controlerotina.shared.exception.GithubSugestaoNaoEncontradaException;
import com.controlerotina.shared.exception.GithubSugestaoRepositorioNaoLigadoException;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@ExtendWith(MockitoExtension.class)
class GithubSugestaoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID PROJETO_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID SUGESTAO_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Mock
    GithubSugestaoRepository sugestaoRepository;
    @Mock
    ProjetoRepository projetoRepository;
    @Mock
    TarefaRepository tarefaRepository;

    private GithubSugestaoService service;

    @BeforeEach
    void setUp() {
        service = new GithubSugestaoService(
                sugestaoRepository,
                projetoRepository,
                tarefaRepository,
                Clock.fixed(AGORA, ZoneOffset.UTC)
        );
    }

    @Test
    void deveListarSomentePendentesDoUsuarioComProjetoNome() {
        GithubSugestao pendente = sugestao(StatusGithubSugestao.PENDENTE);
        when(sugestaoRepository.findByUsuarioIdAndStatusOrderByCreatedAtDesc(
                USUARIO, StatusGithubSugestao.PENDENTE)).thenReturn(List.of(pendente));
        when(projetoRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any()))
                .thenReturn(List.of(projetoComRepo()));

        List<GithubSugestaoResponse> lista = service.listar(USUARIO, null);

        assertThat(lista).hasSize(1);
        assertThat(lista.getFirst().id()).isEqualTo(SUGESTAO_ID);
        assertThat(lista.getFirst().status()).isEqualTo(StatusGithubSugestao.PENDENTE);
        assertThat(lista.getFirst().projetoNome()).isEqualTo("App");
    }

    @Test
    void deveFiltrarPendentesPorProjeto() {
        when(sugestaoRepository.findByUsuarioIdAndProjetoIdAndStatusOrderByCreatedAtDesc(
                USUARIO, PROJETO_ID, StatusGithubSugestao.PENDENTE)).thenReturn(List.of());

        assertThat(service.listar(USUARIO, PROJETO_ID)).isEmpty();
        verify(sugestaoRepository).findByUsuarioIdAndProjetoIdAndStatusOrderByCreatedAtDesc(
                USUARIO, PROJETO_ID, StatusGithubSugestao.PENDENTE);
        verify(sugestaoRepository, never()).findByUsuarioIdAndStatusOrderByCreatedAtDesc(any(), any());
        verify(projetoRepository, never()).findByUsuarioIdAndIdIn(any(), any());
    }

    @Test
    void deveRetornarListaVaziaQuandoNaoHaPendentes() {
        when(sugestaoRepository.findByUsuarioIdAndStatusOrderByCreatedAtDesc(
                USUARIO, StatusGithubSugestao.PENDENTE)).thenReturn(List.of());

        assertThat(service.listar(USUARIO, null)).isEmpty();
        verify(projetoRepository, never()).findByUsuarioIdAndIdIn(any(), any());
    }

    @Test
    void deveUsarRotuloProjetoRemovidoQuandoProjetoAusente() {
        GithubSugestao pendente = sugestao(StatusGithubSugestao.PENDENTE);
        when(sugestaoRepository.findByUsuarioIdAndStatusOrderByCreatedAtDesc(
                USUARIO, StatusGithubSugestao.PENDENTE)).thenReturn(List.of(pendente));
        when(projetoRepository.findByUsuarioIdAndIdIn(eq(USUARIO), any())).thenReturn(List.of());

        List<GithubSugestaoResponse> lista = service.listar(USUARIO, null);

        assertThat(lista).hasSize(1);
        assertThat(lista.getFirst().projetoNome()).isEqualTo(GithubSugestaoResponse.PROJETO_REMOVIDO);
    }

    @Test
    void deveAceitarComDefaultsCriandoTarefaVinculada() {
        GithubSugestao sugestao = sugestao(StatusGithubSugestao.PENDENTE);
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.of(sugestao));
        when(projetoRepository.findByIdAndUsuarioId(PROJETO_ID, USUARIO)).thenReturn(Optional.of(projetoComRepo()));
        when(tarefaRepository.findMaxOrdemIrmaos(USUARIO, null)).thenReturn(2);
        when(tarefaRepository.save(any(Tarefa.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sugestaoRepository.save(sugestao)).thenReturn(sugestao);

        TarefaResponse response = service.aceitar(USUARIO, SUGESTAO_ID, null);

        assertThat(response.prioridade()).isEqualTo(Prioridade.MEDIA);
        assertThat(response.duracaoMinutos()).isEqualTo(30);
        assertThat(response.prazo()).isNull();
        assertThat(response.projetoId()).isEqualTo(PROJETO_ID);
        assertThat(response.githubIssueId()).isEqualTo(999L);
        assertThat(response.githubRepo()).isEqualTo("dono/app");
        assertThat(response.githubIssueNumero()).isEqualTo(42);
        assertThat(sugestao.getStatus()).isEqualTo(StatusGithubSugestao.ACEITA);

        ArgumentCaptor<Tarefa> captor = ArgumentCaptor.forClass(Tarefa.class);
        verify(tarefaRepository).save(captor.capture());
        assertThat(captor.getValue().getOrdem()).isEqualTo(3);
    }

    @Test
    void deveAceitarComOverrideDeDuracaoEPrioridade() {
        GithubSugestao sugestao = sugestao(StatusGithubSugestao.PENDENTE);
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.of(sugestao));
        when(projetoRepository.findByIdAndUsuarioId(PROJETO_ID, USUARIO)).thenReturn(Optional.of(projetoComRepo()));
        when(tarefaRepository.findMaxOrdemIrmaos(eq(USUARIO), isNull())).thenReturn(0);
        when(tarefaRepository.save(any(Tarefa.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sugestaoRepository.save(sugestao)).thenReturn(sugestao);

        TarefaResponse response = service.aceitar(
                USUARIO, SUGESTAO_ID, new AceitarSugestaoRequest(45, Prioridade.ALTA));

        assertThat(response.duracaoMinutos()).isEqualTo(45);
        assertThat(response.prioridade()).isEqualTo(Prioridade.ALTA);
        assertThat(sugestao.getStatus()).isEqualTo(StatusGithubSugestao.ACEITA);
    }

    @Test
    void naoDeveCriarTarefaQuandoSugestaoDeOutroUsuario() {
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.aceitar(USUARIO, SUGESTAO_ID, null))
                .isInstanceOf(GithubSugestaoNaoEncontradaException.class);

        verify(tarefaRepository, never()).save(any());
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void deveRejeitarAceiteQuandoJaProcessada() {
        GithubSugestao aceita = sugestao(StatusGithubSugestao.ACEITA);
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.of(aceita));

        assertThatThrownBy(() -> service.aceitar(USUARIO, SUGESTAO_ID, null))
                .isInstanceOf(GithubSugestaoJaProcessadaException.class);

        verify(tarefaRepository, never()).save(any());
        assertThat(aceita.getStatus()).isEqualTo(StatusGithubSugestao.ACEITA);
    }

    @Test
    void deveRejeitarAceiteQuandoProjetoSemRepoMantendoPendente() {
        GithubSugestao sugestao = sugestao(StatusGithubSugestao.PENDENTE);
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.of(sugestao));
        Projeto projeto = new Projeto(PROJETO_ID, USUARIO, "App", null, StatusProjeto.ATIVO, AGORA, AGORA);
        when(projetoRepository.findByIdAndUsuarioId(PROJETO_ID, USUARIO)).thenReturn(Optional.of(projeto));

        assertThatThrownBy(() -> service.aceitar(USUARIO, SUGESTAO_ID, null))
                .isInstanceOf(GithubSugestaoRepositorioNaoLigadoException.class);

        assertThat(sugestao.getStatus()).isEqualTo(StatusGithubSugestao.PENDENTE);
        verify(tarefaRepository, never()).save(any());
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void deveDescartarPendenteSemCriarTarefa() {
        GithubSugestao sugestao = sugestao(StatusGithubSugestao.PENDENTE);
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.of(sugestao));
        when(sugestaoRepository.save(sugestao)).thenReturn(sugestao);

        service.descartar(USUARIO, SUGESTAO_ID);

        assertThat(sugestao.getStatus()).isEqualTo(StatusGithubSugestao.DESCARTADA);
        verify(tarefaRepository, never()).save(any());
    }

    @Test
    void deveRetornar404AoDescartarSugestaoDeOutroUsuario() {
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.descartar(USUARIO, SUGESTAO_ID))
                .isInstanceOf(GithubSugestaoNaoEncontradaException.class);
    }

    @Test
    void deveRetornar409AoDescartarJaProcessada() {
        GithubSugestao descartada = sugestao(StatusGithubSugestao.DESCARTADA);
        when(sugestaoRepository.findByIdAndUsuarioId(SUGESTAO_ID, USUARIO)).thenReturn(Optional.of(descartada));

        assertThatThrownBy(() -> service.descartar(USUARIO, SUGESTAO_ID))
                .isInstanceOf(GithubSugestaoJaProcessadaException.class);

        assertThat(descartada.getStatus()).isEqualTo(StatusGithubSugestao.DESCARTADA);
        verify(sugestaoRepository, never()).save(any());
    }

    private static GithubSugestao sugestao(StatusGithubSugestao status) {
        GithubSugestao s = new GithubSugestao(
                SUGESTAO_ID,
                USUARIO,
                PROJETO_ID,
                "dono/app",
                42,
                999L,
                "Issue",
                "corpo",
                "https://github.com/dono/app/issues/42",
                AGORA
        );
        if (status == StatusGithubSugestao.ACEITA) {
            s.marcarAceita(AGORA);
        } else if (status == StatusGithubSugestao.DESCARTADA) {
            s.marcarDescartada(AGORA);
        }
        return s;
    }

    private static Projeto projetoComRepo() {
        Projeto projeto = new Projeto(PROJETO_ID, USUARIO, "App", null, StatusProjeto.ATIVO, AGORA, AGORA);
        projeto.ligarRepoGithub(10L, "dono/app", AGORA);
        return projeto;
    }
}
