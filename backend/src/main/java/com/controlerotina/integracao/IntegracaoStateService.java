package com.controlerotina.integracao;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.controlerotina.config.JwtSecretValidator;
import com.controlerotina.config.SecurityProperties;
import com.controlerotina.shared.exception.StateIntegracaoInvalidoException;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * {@code state} dos fluxos de conexão com serviços externos: JWT HS256 com o segredo do access token,
 * mas {@code aud = integracao-<provedor>}, então um não passa pelo outro. Vale {@link #VALIDADE}.
 */
@Service
public class IntegracaoStateService {

    public static final Duration VALIDADE = Duration.ofMinutes(10);
    static final String PREFIXO_AUDIENCE = "integracao-";

    private final String issuer;
    private final Clock clock;
    private final MACSigner signer;
    private final MACVerifier verifier;

    public IntegracaoStateService(SecurityProperties securityProperties, Clock clock, JwtSecretValidator validator) {
        Objects.requireNonNull(validator, "validator");
        this.issuer = securityProperties.jwt().issuer();
        this.clock = clock;
        byte[] segredo = securityProperties.jwt().secret().getBytes(StandardCharsets.UTF_8);
        try {
            this.signer = new MACSigner(segredo);
            this.verifier = new MACVerifier(segredo);
        } catch (JOSEException e) {
            throw new IllegalStateException("Segredo JWT inválido para HS256", e);
        }
    }

    public String emitir(String provedor, UUID usuarioId) {
        Instant agora = clock.instant();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(PREFIXO_AUDIENCE + provedor)
                .subject(usuarioId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(agora))
                .expirationTime(Date.from(agora.plus(VALIDADE)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Falha ao assinar o state", e);
        }
        return jwt.serialize();
    }

    /** Lança {@link StateIntegracaoInvalidoException} se o state não for deste usuário e provedor, ou se expirou. */
    public void validar(String provedor, UUID usuarioId, String state) {
        if (!valido(provedor, usuarioId, state)) {
            throw new StateIntegracaoInvalidoException();
        }
    }

    private boolean valido(String provedor, UUID usuarioId, String state) {
        if (state == null || state.isBlank()) {
            return false;
        }
        try {
            SignedJWT jwt = SignedJWT.parse(state);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return false;
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date expira = claims.getExpirationTime();
            List<String> audience = claims.getAudience();
            return expira != null && expira.toInstant().isAfter(clock.instant())
                    && issuer.equals(claims.getIssuer())
                    && audience != null && audience.equals(List.of(PREFIXO_AUDIENCE + provedor))
                    && usuarioId.toString().equals(claims.getSubject());
        } catch (Exception e) {
            return false;
        }
    }
}
