package com.controlerotina.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.dto.AccessTokenResponse;
import com.controlerotina.auth.dto.AgenteResponse;
import com.controlerotina.auth.dto.AutorizacaoDispositivoResponse;
import com.controlerotina.auth.dto.CodigoDispositivoResponse;
import com.controlerotina.auth.entity.AutorizacaoDispositivo;
import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.entity.StatusAutorizacao;
import com.controlerotina.auth.jwt.JwtService;
import com.controlerotina.auth.repository.AutorizacaoDispositivoRepository;
import com.controlerotina.shared.exception.DispositivoException;

@Service
public class DispositivoService {

    static final Duration VALIDADE = Duration.ofMinutes(10);
    static final Duration INTERVALO = Duration.ofSeconds(5);
    static final Duration JANELA_RETENCAO = Duration.ofDays(1);
    static final int ROTULO_MAX = 60;
    static final String ROTULO_PADRAO = "Agente MCP";

    private final AutorizacaoDispositivoRepository repository;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final Clock clock;

    public DispositivoService(
            AutorizacaoDispositivoRepository repository,
            RefreshTokenService refreshTokenService,
            JwtService jwtService,
            Clock clock
    ) {
        this.repository = repository;
        this.refreshTokenService = refreshTokenService;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    @Transactional
    public CodigoDispositivoResponse solicitarCodigo(String rotuloBruto) {
        String rotulo = rotuloBruto == null || rotuloBruto.isBlank() ? ROTULO_PADRAO : rotuloBruto.trim();
        if (rotulo.length() > ROTULO_MAX || !imprimivel(rotulo)) {
            throw DispositivoException.rotuloInvalido();
        }
        Instant agora = clock.instant();
        String deviceCode = CodigoDispositivo.gerarDeviceCode();
        String userCode = CodigoDispositivo.gerarUserCode();
        repository.save(new AutorizacaoDispositivo(UUID.randomUUID(), CodigoDispositivo.hashDeviceCode(deviceCode),
                CodigoDispositivo.hashUserCode(userCode), rotulo, agora.plus(VALIDADE), agora));
        return new CodigoDispositivoResponse(deviceCode, userCode, (int) VALIDADE.toSeconds(), (int) INTERVALO.toSeconds());
    }

    /** Rejeita controle, formatação (bidi, zero-width), separadores de linha, uso privado e não atribuídos. */
    private static boolean imprimivel(String texto) {
        return texto.codePoints().noneMatch(cp -> switch (Character.getType(cp)) {
            case Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
                    Character.PRIVATE_USE, Character.SURROGATE, Character.UNASSIGNED -> true;
            default -> false;
        });
    }

    @Transactional(readOnly = true)
    public AutorizacaoDispositivoResponse consultar(String userCode) {
        AutorizacaoDispositivo a = repository.findByUserCodeHash(CodigoDispositivo.hashUserCode(userCode))
                .filter(x -> x.getStatus() == StatusAutorizacao.PENDENTE && x.getExpiresAt().isAfter(clock.instant()))
                .orElseThrow(DispositivoException::codigoNaoEncontrado);
        return new AutorizacaoDispositivoResponse(a.getRotulo(), a.getStatus().name(), a.getCreatedAt(), a.getExpiresAt());
    }

    @Transactional
    public void aprovar(String userCode, UUID usuarioId) {
        String hash = CodigoDispositivo.hashUserCode(userCode);
        if (repository.aprovar(hash, usuarioId, clock.instant()) == 0 && !jaAprovadoPor(hash, usuarioId)) {
            throw falhaDeDecisao(hash);
        }
    }

    /** Clique duplo: o mesmo usuário aprovando de novo (ainda no prazo) é idempotente. */
    private boolean jaAprovadoPor(String hash, UUID usuarioId) {
        return repository.findByUserCodeHash(hash)
                .filter(a -> a.getExpiresAt().isAfter(clock.instant()))
                .filter(a -> a.getStatus() == StatusAutorizacao.APROVADO || a.getStatus() == StatusAutorizacao.ENTREGUE)
                .filter(a -> usuarioId.equals(a.getUsuarioId()))
                .isPresent();
    }

    @Transactional
    public void negar(String userCode, UUID usuarioId) {
        String hash = CodigoDispositivo.hashUserCode(userCode);
        if (repository.negar(hash, usuarioId, clock.instant()) == 0) {
            throw falhaDeDecisao(hash);
        }
    }

    /** Já decidido e no prazo = 409; inexistente ou expirado = 404 (nunca revela o motivo além disso). */
    private DispositivoException falhaDeDecisao(String hash) {
        boolean decididoNoPrazo = repository.findByUserCodeHash(hash)
                .filter(a -> a.getExpiresAt().isAfter(clock.instant()))
                .isPresent();
        return decididoNoPrazo ? DispositivoException.codigoJaDecidido() : DispositivoException.codigoNaoEncontrado();
    }

    /** Vazio = ainda pendente (o controller responde 202). */
    @Transactional
    public Optional<AuthService.SessaoTokens> trocar(String deviceCode) {
        AutorizacaoDispositivo a = repository.findByDeviceCodeHash(CodigoDispositivo.hashDeviceCode(deviceCode))
                .orElseThrow(DispositivoException::codigoNaoEncontrado);
        Instant agora = clock.instant();
        if (repository.registrarConsulta(a.getId(), agora, agora.minus(INTERVALO)) == 0) {
            throw DispositivoException.muitasTentativas();
        }
        switch (a.getStatus()) {
            case NEGADO -> throw DispositivoException.autorizacaoNegada();
            case ENTREGUE -> throw DispositivoException.codigoJaUtilizado();
            default -> { }
        }
        if (!a.getExpiresAt().isAfter(agora)) {
            throw DispositivoException.codigoExpirado();
        }
        if (a.getStatus() == StatusAutorizacao.PENDENTE) {
            return Optional.empty();
        }
        if (repository.entregar(a.getId()) == 0) {
            throw DispositivoException.codigoJaUtilizado();
        }
        String access = jwtService.emitirAccessToken(a.getUsuarioId(), OrigemSessao.MCP);
        String refresh = refreshTokenService.emitirAgente(a.getUsuarioId(), a.getRotulo());
        return Optional.of(new AuthService.SessaoTokens(new AccessTokenResponse(access), refresh, true));
    }

    @Transactional(readOnly = true)
    public List<AgenteResponse> listarAgentes(UUID usuarioId) {
        return refreshTokenService.listarAgentes(usuarioId).stream()
                // shortcut: criadoEm é o da última rotação do token ativo; guardar o da conexão se a UI precisar
                .map(t -> new AgenteResponse(t.getAgenteId(), t.getRotulo(), t.getCreatedAt(), t.getUltimoUsoEm()))
                .toList();
    }

    @Transactional
    public void revogarAgente(UUID usuarioId, UUID agenteId) {
        if (!refreshTokenService.revogarAgente(usuarioId, agenteId)) {
            throw DispositivoException.agenteNaoEncontrado();
        }
    }

    @Transactional
    public int limparAntigos() {
        return repository.deleteVencidosAntesDe(clock.instant().minus(JANELA_RETENCAO));
    }
}
