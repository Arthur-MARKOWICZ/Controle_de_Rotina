package com.controlerotina.projeto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
import org.springframework.transaction.PlatformTransactionManager;

import com.controlerotina.decidir.repository.ItemDecidirRepository;
import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.service.RepositorioGithubService;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.projeto.dto.AtualizarProjetoRequest;
import com.controlerotina.projeto.dto.ProjetoResponse;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.ProjetoNaoEncontradoException;
import com.controlerotina.shared.exception.RepositorioForaDaInstalacaoException;
import com.controlerotina.shared.exception.RepositorioJaLigadoException;
import com.controlerotina.tag.service.TagVinculoService;

/** {@code atualizar} com {@code githubRepoId}: quando consulta o GitHub, o que grava e o que não muda. */
class ProjetoServiceGithubRepoTest {

    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant AGORA = Instant.parse("2026-11-26T03:00:00Z");
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID PROJETO_ID = UUID.randomUUID();

    private ProjetoRepository projetoRepository;
    private TagVinculoService tagVinculoService;
    private RepositorioGithubService repositorioGithubService;
    private ProjetoService service;
    private Projeto projeto;

    @BeforeEach
    void setUp() {
        projetoRepository = mock(ProjetoRepository.class);
        tagVinculoService = mock(TagVinculoService.class);
        ObjetivoVinculoService objetivoVinculoService = mock(ObjetivoVinculoService.class);
        EsperaService esperaService = mock(EsperaService.class);
        repositorioGithubService = mock(RepositorioGithubService.class);
        service = new ProjetoService(projetoRepository, tagVinculoService, objetivoVinculoService,
                mock(ItemDecidirRepository.class), esperaService, repositorioGithubService,
                mock(PlatformTransactionManager.class), Clock.fixed(AGORA, ZoneOffset.UTC));

        projeto = new Projeto(PROJETO_ID, USUARIO, "Antigo", null, StatusProjeto.ATIVO, CRIADO, CRIADO);
        when(projetoRepository.findByIdAndUsuarioId(PROJETO_ID, USUARIO)).thenReturn(Optional.of(projeto));
        when(projetoRepository.findByUsuarioIdAndGithubRepoId(eq(USUARIO), anyLong())).thenReturn(Optional.empty());
        when(tagVinculoService.listarTagsProjeto(any())).thenReturn(List.of());
        when(objetivoVinculoService.listarObjetivosProjeto(any())).thenReturn(List.of());
        when(esperaService.enriquecerProjetos(eq(USUARIO), any())).thenReturn(EsperasDeOrigem.vazio());
    }

    private static AtualizarProjetoRequest comRepo(String nome, Long repoId) {
        return new AtualizarProjetoRequest(nome, null, null, false, null, false, repoId, true);
    }

    private static AtualizarProjetoRequest semRepo(String nome) {
        return new AtualizarProjetoRequest(nome, null, null, false, null, false);
    }

    @Test
    void deveLigarRepoResolvidoPeloGithub() {
        when(repositorioGithubService.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", true));

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, comRepo(null, 10L));

        assertThat(resposta.githubRepoId()).isEqualTo(10L);
        assertThat(resposta.githubRepo()).isEqualTo("dono/app");
        verify(projetoRepository).saveAndFlush(projeto);
    }

    @Test
    void mesmoRepoAtualNaoDeveConsultarOGithub() {
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, comRepo(null, 10L));

        assertThat(resposta.githubRepoId()).isEqualTo(10L);
        verify(repositorioGithubService, never()).resolver(any(), anyLong());
    }

    @Test
    void campoAusenteNaoDeveConsultarNemMexerNoRepo() {
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, semRepo("Novo"));

        assertThat(resposta.nome()).isEqualTo("Novo");
        assertThat(resposta.githubRepoId()).isEqualTo(10L);
        verify(repositorioGithubService, never()).resolver(any(), anyLong());
    }

    @Test
    void nullDeveDesligarSemConsultarOGithub() {
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, comRepo(null, null));

        assertThat(resposta.githubRepoId()).isNull();
        assertThat(resposta.githubRepo()).isNull();
        verify(repositorioGithubService, never()).resolver(any(), anyLong());
    }

    @Test
    void repoForaDaInstalacaoNaoDeveGravarNomeDoMesmoRequest() {
        when(repositorioGithubService.resolver(USUARIO, 99L)).thenThrow(new RepositorioForaDaInstalacaoException(99L));

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, comRepo("Novo", 99L)))
                .isInstanceOf(RepositorioForaDaInstalacaoException.class);

        assertThat(projeto.getNome()).isEqualTo("Antigo");
        assertThat(projeto.getGithubRepoId()).isNull();
        verify(projetoRepository, never()).saveAndFlush(any());
    }

    @Test
    void projetoDeOutroUsuarioNaoDeveConsultarOGithub() {
        UUID alheio = UUID.randomUUID();
        when(projetoRepository.findByIdAndUsuarioId(alheio, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizar(USUARIO, alheio, comRepo(null, 10L)))
                .isInstanceOf(ProjetoNaoEncontradoException.class);
        verify(repositorioGithubService, never()).resolver(any(), anyLong());
    }

    @Test
    void repoEmOutroProjetoDeveLancarConflitoComProjetoId() {
        Projeto outro = new Projeto(UUID.randomUUID(), USUARIO, "Outro", null, StatusProjeto.ARQUIVADO, CRIADO, CRIADO);
        outro.ligarRepoGithub(10L, "dono/app", CRIADO);
        when(repositorioGithubService.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", false));
        when(projetoRepository.findByUsuarioIdAndGithubRepoId(USUARIO, 10L)).thenReturn(Optional.of(outro));

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, comRepo(null, 10L)))
                .isInstanceOf(RepositorioJaLigadoException.class)
                .satisfies(e -> assertThat(((RepositorioJaLigadoException) e).getBody().getProperties())
                        .containsEntry("projetoId", outro.getId()));
        assertThat(projeto.getGithubRepoId()).isNull();
    }

    @Test
    void falhaDoGithubDevePropagarSemEscrever() {
        when(repositorioGithubService.resolver(USUARIO, 10L)).thenThrow(new GithubIndisponivelException());

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, comRepo("Novo", 10L)))
                .isInstanceOf(GithubIndisponivelException.class);
        assertThat(projeto.getNome()).isEqualTo("Antigo");
        verify(projetoRepository, never()).saveAndFlush(any());
    }
}
