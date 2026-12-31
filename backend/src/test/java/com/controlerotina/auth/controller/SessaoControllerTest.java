package com.controlerotina.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.controlerotina.auth.dto.SessaoResponse;
import com.controlerotina.auth.jwt.JwtAuthenticationFilter;
import com.controlerotina.auth.service.SessaoService;
import com.controlerotina.shared.exception.AgenteSemPermissaoException;
import com.controlerotina.shared.exception.SessaoException;

@ExtendWith(MockitoExtension.class)
class SessaoControllerTest {

    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID SESSAO = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Mock
    SessaoService sessaoService;

    @InjectMocks
    SessaoController controller;

    @Test
    void deveListarSessoesDoUsuario() {
        SessaoResponse item = new SessaoResponse(SESSAO, Instant.parse("2026-12-30T12:00:00Z"), null, "Chrome no Windows", true);
        when(sessaoService.listar(USUARIO, "cookie")).thenReturn(List.of(item));

        assertThat(controller.listar(USUARIO, "cookie", null)).containsExactly(item);
    }

    @Test
    void deveEncerrarSessaoEResponderSemConteudo() {
        var resposta = controller.revogar(SESSAO, USUARIO, false);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(sessaoService).revogar(USUARIO, SESSAO);
    }

    @Test
    void deveEncerrarOutrasSessoesEResponderSemConteudo() {
        var resposta = controller.revogarOutras(USUARIO, "cookie", false);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(sessaoService).revogarOutras(USUARIO, "cookie");
    }

    @Test
    void agenteNaoDeveListarSessoes() {
        assertThatThrownBy(() -> controller.listar(USUARIO, "cookie", true))
                .isInstanceOf(AgenteSemPermissaoException.class)
                .satisfies(ex -> assertThat(((AgenteSemPermissaoException) ex).getBody().getTitle())
                        .isEqualTo(JwtAuthenticationFilter.TITULO_AGENTE_SEM_PERMISSAO));
        verify(sessaoService, never()).listar(USUARIO, "cookie");
    }

    @Test
    void agenteNaoDeveEncerrarSessao() {
        assertThatThrownBy(() -> controller.revogar(SESSAO, USUARIO, true))
                .isInstanceOf(AgenteSemPermissaoException.class)
                .satisfies(ex -> assertThat(((AgenteSemPermissaoException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));
        verify(sessaoService, never()).revogar(USUARIO, SESSAO);
    }

    @Test
    void agenteNaoDeveEncerrarOutrasSessoes() {
        assertThatThrownBy(() -> controller.revogarOutras(USUARIO, "cookie", true))
                .isInstanceOf(AgenteSemPermissaoException.class)
                .satisfies(ex -> assertThat(((AgenteSemPermissaoException) ex).getBody().getTitle())
                        .isEqualTo(JwtAuthenticationFilter.TITULO_AGENTE_SEM_PERMISSAO));
        verify(sessaoService, never()).revogarOutras(USUARIO, "cookie");
    }

    @Test
    void devePropagarSessaoNaoEncontrada() {
        org.mockito.Mockito.doThrow(SessaoException.naoEncontrada()).when(sessaoService).revogar(USUARIO, SESSAO);

        assertThatThrownBy(() -> controller.revogar(SESSAO, USUARIO, null))
                .isInstanceOf(SessaoException.class)
                .satisfies(ex -> assertThat(((SessaoException) ex).getBody().getTitle()).isEqualTo("Sessão não encontrada"));
    }

    @Test
    void devePropagarSessaoAtualNaoIdentificada() {
        org.mockito.Mockito.doThrow(SessaoException.atualNaoIdentificada()).when(sessaoService).revogarOutras(USUARIO, null);

        assertThatThrownBy(() -> controller.revogarOutras(USUARIO, null, null))
                .isInstanceOf(SessaoException.class)
                .satisfies(ex -> assertThat(((SessaoException) ex).getBody().getTitle())
                        .isEqualTo("Sessão atual não identificada"));
    }
}
