package com.controlerotina.integracao.github.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.controlerotina.integracao.github.client.GithubAppClient;
import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.GithubNaoConectadoException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.controlerotina.shared.exception.RepositorioForaDaInstalacaoException;

class RepositorioGithubServiceTest {

    private static final UUID USUARIO = UUID.randomUUID();
    private static final RepoGithub APP = new RepoGithub(10, "dono/app", true);
    private static final RepoGithub SITE = new RepoGithub(11, "dono/site", false);

    private GithubInstalacaoRepository instalacoes;
    private GithubAppClient client;
    private RepositorioGithubService service;

    @BeforeEach
    void setUp() {
        instalacoes = mock(GithubInstalacaoRepository.class);
        client = mock(GithubAppClient.class);
        service = new RepositorioGithubService(instalacoes, client);
        when(client.disponivel()).thenReturn(true);
    }

    private void conectado(long installationId) {
        when(instalacoes.findByUsuarioId(USUARIO)).thenReturn(Optional.of(
                new GithubInstalacao(UUID.randomUUID(), USUARIO, installationId, "fulano", Instant.EPOCH)));
    }

    @Test
    void deveResolverRepoPeloId() {
        conectado(123);
        when(client.listarRepositorios(123)).thenReturn(List.of(APP, SITE));

        assertThat(service.resolver(USUARIO, 11)).isEqualTo(SITE);
    }

    @Test
    void deveListarOsReposDaInstalacaoDoUsuario() {
        conectado(123);
        when(client.listarRepositorios(123)).thenReturn(List.of(APP, SITE));

        assertThat(service.listar(USUARIO)).containsExactly(APP, SITE);
    }

    @Test
    void deveDevolverListaVaziaQuandoInstalacaoNaoTemRepos() {
        conectado(123);
        when(client.listarRepositorios(123)).thenReturn(List.of());

        assertThat(service.listar(USUARIO)).isEmpty();
    }

    @Test
    void repoDeOutraInstalacaoDeveSerForaDaInstalacao() {
        conectado(123);
        when(client.listarRepositorios(123)).thenReturn(List.of(APP));

        assertThatThrownBy(() -> service.resolver(USUARIO, 11))
                .isInstanceOf(RepositorioForaDaInstalacaoException.class)
                .satisfies(e -> assertThat(((RepositorioForaDaInstalacaoException) e).getBody().getProperties())
                        .containsEntry("githubRepoId", 11L));
    }

    @Test
    void semVinculoNaoDeveConsultarOGithub() {
        when(instalacoes.findByUsuarioId(USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listar(USUARIO)).isInstanceOf(GithubNaoConectadoException.class);
        verify(client, never()).listarRepositorios(anyLong());
    }

    @Test
    void integracaoIndisponivelDeveLancar503SemLerVinculo() {
        when(client.disponivel()).thenReturn(false);

        assertThatThrownBy(() -> service.resolver(USUARIO, 10))
                .isInstanceOf(IntegracaoGithubIndisponivelException.class);
        verify(instalacoes, never()).findByUsuarioId(USUARIO);
    }

    @Test
    void falhaDoGithubDevePropagar() {
        conectado(123);
        when(client.listarRepositorios(123)).thenThrow(new GithubIndisponivelException());

        assertThatThrownBy(() -> service.resolver(USUARIO, 10)).isInstanceOf(GithubIndisponivelException.class);
    }

    // ---------- exigirEscritaEmIssues ----------

    private static com.controlerotina.integracao.github.client.InstalacaoGithub instalacao(boolean issuesEscrita) {
        return new com.controlerotina.integracao.github.client.InstalacaoGithub(123, "fulano", issuesEscrita, null, "User");
    }

    @Test
    void exigirEscritaDeveAceitarInstalacaoComPermissao() {
        conectado(123);
        when(client.buscarInstalacao(123)).thenReturn(Optional.of(instalacao(true)));

        service.exigirEscritaEmIssues(USUARIO);

        verify(client).buscarInstalacao(123);
    }

    @Test
    void exigirEscritaSemPermissaoDeveLancar422() {
        conectado(123);
        when(client.buscarInstalacao(123)).thenReturn(Optional.of(instalacao(false)));

        assertThatThrownBy(() -> service.exigirEscritaEmIssues(USUARIO))
                .isInstanceOf(com.controlerotina.shared.exception.PermissaoGithubAusenteException.class)
                .satisfies(e -> assertThat(((org.springframework.web.ErrorResponseException) e).getStatusCode().value())
                        .isEqualTo(422));
    }

    @Test
    void exigirEscritaSemVinculoNaoDeveConsultarOGithub() {
        when(instalacoes.findByUsuarioId(USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.exigirEscritaEmIssues(USUARIO)).isInstanceOf(GithubNaoConectadoException.class);
        verify(client, never()).buscarInstalacao(anyLong());
    }

    @Test
    void exigirEscritaComInstalacaoRemovidaNoGithubDeveLancarNaoConectado() {
        conectado(123);
        when(client.buscarInstalacao(123)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.exigirEscritaEmIssues(USUARIO)).isInstanceOf(GithubNaoConectadoException.class);
    }

    @Test
    void exigirEscritaComIntegracaoIndisponivelDeveLancarSemLerVinculo() {
        when(client.disponivel()).thenReturn(false);

        assertThatThrownBy(() -> service.exigirEscritaEmIssues(USUARIO))
                .isInstanceOf(IntegracaoGithubIndisponivelException.class);
        verify(instalacoes, never()).findByUsuarioId(USUARIO);
    }

    @Test
    void exigirEscritaComGithubForaDoArDevePropagar() {
        conectado(123);
        when(client.buscarInstalacao(123)).thenThrow(new GithubIndisponivelException());

        assertThatThrownBy(() -> service.exigirEscritaEmIssues(USUARIO)).isInstanceOf(GithubIndisponivelException.class);
    }
}
