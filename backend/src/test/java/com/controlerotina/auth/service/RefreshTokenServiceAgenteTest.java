package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.entity.RefreshToken;
import com.controlerotina.auth.repository.RefreshTokenRepository;
import com.controlerotina.config.SecurityProperties;
import com.controlerotina.shared.exception.CredenciaisInvalidasException;

/** Rotação do refresh de agente MCP: origem, rotulo e agente_id sobrevivem; ultimo_uso_em avança. */
@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceAgenteTest {

    private static final Instant ANTES = Instant.parse("2026-12-21T12:00:00Z");
    private static final Instant AGORA = Instant.parse("2026-12-21T15:00:00Z");
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID AGENTE = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Mock
    RefreshTokenRepository repository;

    @Mock
    SessaoLock sessaoLock;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        SecurityProperties properties = new SecurityProperties(
                new SecurityProperties.Jwt("controle-rotina-test-secret-key-min-32-chars!",
                        Duration.ofMinutes(15), Duration.ofDays(5), Duration.ofDays(30),
                        "controle-rotina", "controle-rotina-api"),
                new SecurityProperties.RefreshCookie("refresh_token", "/auth", true, false, "Lax"));
        service = new RefreshTokenService(repository, properties, Clock.fixed(AGORA, ZoneOffset.UTC), Duration.ofSeconds(10), sessaoLock);
        lenient().when(repository.revogarSeAtivo(any(), any())).thenReturn(1);
    }

    private static RefreshToken agente(String bruto, Instant expira) {
        return RefreshToken.paraAgente(UUID.randomUUID(), USUARIO, TokenOpaco.hash(bruto), expira, ANTES, "Linux, Cursor", AGENTE);
    }

    private RefreshToken salvoDaRotacao() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void deveManterOrigemRotuloEAgenteIdAoRotacionar() {
        when(repository.findByTokenHash(TokenOpaco.hash("velho"))).thenReturn(Optional.of(agente("velho", AGORA.plus(Duration.ofDays(1)))));
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.rotacionar("velho");

        RefreshToken novo = salvoDaRotacao();
        assertThat(novo.getOrigem()).isEqualTo(OrigemSessao.MCP);
        assertThat(novo.getRotulo()).isEqualTo("Linux, Cursor");
        assertThat(novo.getAgenteId()).isEqualTo(AGENTE);
        assertThat(novo.isLembrar()).isTrue();
    }

    @Test
    void deveAtualizarUltimoUsoEmNaRotacao() {
        when(repository.findByTokenHash(TokenOpaco.hash("velho"))).thenReturn(Optional.of(agente("velho", AGORA.plus(Duration.ofDays(1)))));
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.rotacionar("velho");

        assertThat(salvoDaRotacao().getUltimoUsoEm()).isEqualTo(AGORA);
    }

    @Test
    void deveEmitirTokenDeAgenteMcpComRotuloLembrarEAgenteIdNovo() {
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        String bruto = service.emitirAgente(USUARIO, "Linux, Cursor");

        RefreshToken salvo = salvoDaRotacao();
        assertThat(salvo.getTokenHash()).isEqualTo(TokenOpaco.hash(bruto));
        assertThat(salvo.getOrigem()).isEqualTo(OrigemSessao.MCP);
        assertThat(salvo.getRotulo()).isEqualTo("Linux, Cursor");
        assertThat(salvo.getAgenteId()).isNotNull();
        assertThat(salvo.isLembrar()).isTrue();
        assertThat(salvo.getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(30)));
    }

    @Test
    void sessaoWebNaoDeveGanharRotuloNemAgenteIdNaRotacao() {
        RefreshToken web = new RefreshToken(UUID.randomUUID(), USUARIO, TokenOpaco.hash("web"),
                AGORA.plus(Duration.ofDays(1)), ANTES, false);
        when(repository.findByTokenHash(TokenOpaco.hash("web"))).thenReturn(Optional.of(web));
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.rotacionar("web");

        RefreshToken novo = salvoDaRotacao();
        assertThat(novo.getOrigem()).isEqualTo(OrigemSessao.WEB);
        assertThat(novo.getRotulo()).isNull();
        assertThat(novo.getAgenteId()).isNull();
    }

    @Test
    void tokenDeAgenteRevogadoNaoDeveRotacionarNemDerrubarAFamiliaDoUsuario() {
        RefreshToken revogado = agente("revogado", AGORA.plus(Duration.ofDays(1)));
        revogado.revogar(ANTES);
        when(repository.findByTokenHash(TokenOpaco.hash("revogado"))).thenReturn(Optional.of(revogado));

        assertThatThrownBy(() -> service.rotacionar("revogado")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(repository, never()).save(any(RefreshToken.class));
        verify(repository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
        verify(repository, times(2)).revogarAgente(USUARIO, AGENTE, AGORA);
    }

    @Test
    void reusoDeTokenDeAgenteJaRotacionadoDeveRevogarSoOAgente() {
        RefreshToken gasto = agente("gasto", AGORA.plus(Duration.ofDays(1)));
        gasto.revogar(ANTES);
        when(repository.findByTokenHash(TokenOpaco.hash("gasto"))).thenReturn(Optional.of(gasto));

        assertThatThrownBy(() -> service.rotacionar("gasto")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(repository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
        verify(repository, times(2)).revogarAgente(USUARIO, AGENTE, AGORA);
    }

    @Test
    void reusoDeAgenteDentroDaJanelaDeRotacaoNaoDeveRevogarOAgente() {
        RefreshToken gasto = agente("gasto", AGORA.plus(Duration.ofDays(1)));
        gasto.revogar(AGORA.minusSeconds(3));
        when(repository.findByTokenHash(TokenOpaco.hash("gasto"))).thenReturn(Optional.of(gasto));
        when(repository.existeSucessorDeRotacao(USUARIO, OrigemSessao.MCP, AGORA.minusSeconds(3), gasto.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.rotacionar("gasto")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(repository, never()).revogarAgente(any(), any(), any());
        verify(repository, never()).save(any(RefreshToken.class));
    }

    @Test
    void reusoDeAgenteForaDaJanelaDeveRevogarSoOAgente() {
        RefreshToken gasto = agente("gasto", AGORA.plus(Duration.ofDays(1)));
        gasto.revogar(AGORA.minusSeconds(11));
        when(repository.findByTokenHash(TokenOpaco.hash("gasto"))).thenReturn(Optional.of(gasto));
        lenient().when(repository.existeSucessorDeRotacao(any(), any(), any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.rotacionar("gasto")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(repository, times(2)).revogarAgente(USUARIO, AGENTE, AGORA);
        verify(repository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
    }

    @Test
    void rotacaoPerdidaNaCorridaDeAgenteDeveDarCredenciaisInvalidasSemSalvarNovoERevogarSoOAgente() {
        RefreshToken atual = agente("corrida", AGORA.plus(Duration.ofDays(1)));
        when(repository.findByTokenHash(TokenOpaco.hash("corrida"))).thenReturn(Optional.of(atual));
        when(repository.revogarSeAtivo(atual.getId(), AGORA)).thenReturn(0);

        assertThatThrownBy(() -> service.rotacionar("corrida")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(repository, never()).save(any(RefreshToken.class));
        verify(repository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
        verify(repository, times(2)).revogarAgente(USUARIO, AGENTE, AGORA);
    }

    @Test
    void rotacaoDeAgenteDeveDevolverOrigemMcp() {
        when(repository.findByTokenHash(TokenOpaco.hash("velho"))).thenReturn(Optional.of(agente("velho", AGORA.plus(Duration.ofDays(1)))));
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.rotacionar("velho").origem()).isEqualTo(OrigemSessao.MCP);
    }

    @Test
    void revogarAgenteDeveRepetirOUpdateParaPegarTokenCriadoPorRotacaoConcorrente() {
        when(repository.revogarAgente(USUARIO, AGENTE, AGORA)).thenReturn(0, 1);

        assertThat(service.revogarAgente(USUARIO, AGENTE)).isTrue();

        verify(repository, times(2)).revogarAgente(USUARIO, AGENTE, AGORA);
    }

    @Test
    void revogarAgenteSemTokensAtivosDeveRetornarFalse() {
        when(repository.revogarAgente(USUARIO, AGENTE, AGORA)).thenReturn(0);

        assertThat(service.revogarAgente(USUARIO, AGENTE)).isFalse();
    }

    @Test
    void tokenDeAgenteExpiradoNaoDeveRotacionar() {
        when(repository.findByTokenHash(TokenOpaco.hash("exp"))).thenReturn(Optional.of(agente("exp", AGORA.minusSeconds(1))));

        assertThatThrownBy(() -> service.rotacionar("exp")).isInstanceOf(CredenciaisInvalidasException.class);
    }

    @Test
    void tokenDesconhecidoNaoDeveRotacionar() {
        when(repository.findByTokenHash(TokenOpaco.hash("nada"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotacionar("nada")).isInstanceOf(CredenciaisInvalidasException.class);
    }

    @Test
    void rotacaoDeAgenteDeveRevogarOTokenAnterior() {
        RefreshToken atual = agente("velho", AGORA.plus(Duration.ofDays(1)));
        when(repository.findByTokenHash(TokenOpaco.hash("velho"))).thenReturn(Optional.of(atual));
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.rotacionar("velho");

        verify(repository).revogarSeAtivo(atual.getId(), AGORA);
    }
}
