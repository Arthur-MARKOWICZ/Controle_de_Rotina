package com.controlerotina.auth.service;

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

import com.controlerotina.auth.dto.SessaoResponse;
import com.controlerotina.auth.entity.RefreshToken;
import com.controlerotina.shared.exception.SessaoException;

@ExtendWith(MockitoExtension.class)
class SessaoServiceTest {

    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID SESSAO = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final Instant AGORA = Instant.parse("2026-12-30T12:00:00Z");

    @Mock
    RefreshTokenService refreshTokenService;

    @InjectMocks
    SessaoService service;

    @Test
    void deveListarComSessaoAtualPrimeiro() {
        RefreshToken atual = token(SESSAO, AGORA);
        RefreshToken outra = token(UUID.randomUUID(), AGORA.minusSeconds(60));
        when(refreshTokenService.sessaoAtualDoCookie("cookie", USUARIO)).thenReturn(atual);
        when(refreshTokenService.listarSessoesWeb(USUARIO)).thenReturn(List.of(outra, atual));

        List<SessaoResponse> lista = service.listar(USUARIO, "cookie");

        assertThat(lista).hasSize(2);
        assertThat(lista.get(0).atual()).isTrue();
        assertThat(lista.get(0).id()).isEqualTo(SESSAO);
        assertThat(lista.get(1).atual()).isFalse();
    }

    @Test
    void deveListarSemMarcarAtualQuandoCookieNaoConfere() {
        RefreshToken outra = token(SESSAO, AGORA);
        when(refreshTokenService.sessaoAtualDoCookie(null, USUARIO)).thenReturn(null);
        when(refreshTokenService.listarSessoesWeb(USUARIO)).thenReturn(List.of(outra));

        List<SessaoResponse> lista = service.listar(USUARIO, null);

        assertThat(lista).singleElement().extracting(SessaoResponse::atual).isEqualTo(false);
    }

    @Test
    void deveAtribuirSessaoPreguicosaAoListar() {
        RefreshToken semId = new RefreshToken(UUID.randomUUID(), USUARIO, "h", AGORA.plusSeconds(60), AGORA, false);
        RefreshToken comId = token(SESSAO, AGORA);
        when(refreshTokenService.sessaoAtualDoCookie("cookie", USUARIO)).thenReturn(semId, comId);
        when(refreshTokenService.listarSessoesWeb(USUARIO)).thenReturn(List.of(comId));

        List<SessaoResponse> lista = service.listar(USUARIO, "cookie");

        assertThat(lista.get(0).atual()).isTrue();
        verify(refreshTokenService, org.mockito.Mockito.atLeastOnce()).listarSessoesWeb(USUARIO);
    }

    @Test
    void deveRevogarSessaoDoUsuario() {
        when(refreshTokenService.revogarSessao(USUARIO, SESSAO)).thenReturn(true);

        service.revogar(USUARIO, SESSAO);

        verify(refreshTokenService).revogarSessao(USUARIO, SESSAO);
    }

    @Test
    void deveFalharQuandoSessaoNaoExiste() {
        when(refreshTokenService.revogarSessao(USUARIO, SESSAO)).thenReturn(false);

        assertThatThrownBy(() -> service.revogar(USUARIO, SESSAO))
                .isInstanceOf(SessaoException.class)
                .satisfies(ex -> assertThat(((SessaoException) ex).getBody().getTitle()).isEqualTo("Sessão não encontrada"));
    }

    @Test
    void deveRevogarOutrasQuandoSessaoAtualIdentificada() {
        RefreshToken atual = token(SESSAO, AGORA);
        when(refreshTokenService.sessaoAtualDoCookie("cookie", USUARIO)).thenReturn(atual);

        service.revogarOutras(USUARIO, "cookie");

        verify(refreshTokenService).revogarOutrasSessoes(USUARIO, SESSAO);
    }

    @Test
    void naoDeveRevogarNadaQuandoSessaoAtualAusente() {
        when(refreshTokenService.sessaoAtualDoCookie(null, USUARIO)).thenReturn(null);

        assertThatThrownBy(() -> service.revogarOutras(USUARIO, null))
                .isInstanceOf(SessaoException.class)
                .satisfies(ex -> assertThat(((SessaoException) ex).getBody().getTitle())
                        .isEqualTo("Sessão atual não identificada"));
        verify(refreshTokenService, never()).revogarOutrasSessoes(USUARIO, SESSAO);
    }

    private static RefreshToken token(UUID sessaoId, Instant uso) {
        RefreshToken token = new RefreshToken(UUID.randomUUID(), USUARIO, "h-" + sessaoId, AGORA.plusSeconds(3600), AGORA, false);
        token.atribuirSessao(sessaoId, AGORA, "Chrome no Windows");
        token.registrarUso(uso);
        return token;
    }
}
