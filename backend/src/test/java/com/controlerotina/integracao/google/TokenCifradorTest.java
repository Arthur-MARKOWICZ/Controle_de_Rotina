package com.controlerotina.integracao.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class TokenCifradorTest {

    private static final String TOKEN = "1//refresh-token-super-secreto";

    private final TokenCifrador cifrador = new TokenCifrador(ChaveGoogleTeste.properties());

    @Test
    void deveDecifrarOQueCifrou() {
        assertThat(cifrador.decifrar(cifrador.cifrar(TOKEN))).isEqualTo(TOKEN);
    }

    @Test
    void mesmoTextoCifradoDuasVezesDeveDarResultadosDiferentes() {
        assertThat(cifrador.cifrar(TOKEN)).isNotEqualTo(cifrador.cifrar(TOKEN));
    }

    @Test
    void textoVazioETextoLongoDevemVoltarIntactos() {
        String longo = "x".repeat(4096);

        assertThat(cifrador.decifrar(cifrador.cifrar(""))).isEmpty();
        assertThat(cifrador.decifrar(cifrador.cifrar(longo))).isEqualTo(longo);
    }

    @Test
    void cifradoNaoDeveConterOTextoClaro() {
        String cifrado = cifrador.cifrar(TOKEN);

        assertThat(cifrado).doesNotContain(TOKEN);
        assertThat(new String(Base64.getDecoder().decode(cifrado))).doesNotContain(TOKEN);
    }

    @Test
    void valorAdulteradoDeveLancarTokenCifraExceptionSemOToken() {
        byte[] bytes = Base64.getDecoder().decode(cifrador.cifrar(TOKEN));
        bytes[bytes.length - 1] ^= 1;
        String adulterado = Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> cifrador.decifrar(adulterado))
                .isInstanceOf(TokenCifraException.class)
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    void valorCurtoDemaisDeveLancarTokenCifraException() {
        assertThatThrownBy(() -> cifrador.decifrar(Base64.getEncoder().encodeToString(new byte[10])))
                .isInstanceOf(TokenCifraException.class);
    }

    @Test
    void valorQueNaoEBase64DeveLancarTokenCifraException() {
        assertThatThrownBy(() -> cifrador.decifrar("%%%"))
                .isInstanceOf(TokenCifraException.class);
    }

    @Test
    void chaveDiferenteDeveLancarTokenCifraExceptionSemOToken() {
        String cifrado = cifrador.cifrar(TOKEN);
        TokenCifrador outro = new TokenCifrador(new GoogleCalendarProperties("c", "s", "http://x",
                ChaveGoogleTeste.OUTRA_CHAVE, null, null, null, null));

        assertThatThrownBy(() -> outro.decifrar(cifrado))
                .isInstanceOf(TokenCifraException.class)
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    void semConfiguracaoDeveLancarTokenCifraException() {
        TokenCifrador semChave = new TokenCifrador(new GoogleCalendarProperties(null, null, null, null, null, null, null, null));

        assertThatThrownBy(() -> semChave.cifrar(TOKEN)).isInstanceOf(TokenCifraException.class);
    }
}
