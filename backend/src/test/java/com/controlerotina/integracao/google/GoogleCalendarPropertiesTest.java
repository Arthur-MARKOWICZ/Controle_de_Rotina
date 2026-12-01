package com.controlerotina.integracao.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class GoogleCalendarPropertiesTest {

    private static GoogleCalendarProperties com(String id, String segredo, String uri, String chave) {
        return new GoogleCalendarProperties(id, segredo, uri, chave, null, null, null, null);
    }

    @Test
    void deveFicarDisponivelComOsQuatroValoresPreenchidos() {
        assertThat(ChaveGoogleTeste.properties().disponivel()).isTrue();
    }

    @Test
    void tudoVazioDeveFicarIndisponivelSemErro() {
        GoogleCalendarProperties p = com("", "", "", "");

        assertThat(p.disponivel()).isFalse();
    }

    @Test
    void tudoNuloDeveFicarIndisponivelSemErro() {
        assertThat(com(null, null, null, null).disponivel()).isFalse();
    }

    @Test
    void apenasEspacosDeveContarComoVazio() {
        assertThat(com("  ", " ", "\t", "   ").disponivel()).isFalse();
    }

    @Test
    void urlsDoGoogleDevemTerPadrao() {
        GoogleCalendarProperties p = com(null, null, null, null);

        assertThat(p.oauthUrl()).isEqualTo(GoogleCalendarProperties.OAUTH_URL_PADRAO);
        assertThat(p.tokenUrl()).isEqualTo(GoogleCalendarProperties.TOKEN_URL_PADRAO);
        assertThat(p.revokeUrl()).isEqualTo(GoogleCalendarProperties.REVOKE_URL_PADRAO);
        assertThat(p.calendarApiUrl()).isEqualTo(GoogleCalendarProperties.CALENDAR_API_URL_PADRAO);
    }

    @Test
    void soOClientIdPreenchidoDeveFalharSemRevelarSegredo() {
        assertThatThrownBy(() -> com("cid-secreto-1", "", "", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("incompleta")
                .hasMessageNotContaining("cid-secreto-1");
    }

    @Test
    void faltandoSoAChaveDeveFalhar() {
        assertThatThrownBy(() -> com("cid", "segredo", "http://x", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("incompleta");
    }

    @Test
    void chaveComTamanhoErradoDeveFalharSemRevelarAChave() {
        String curta = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> com("cid", "segredo", "http://x", curta))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes")
                .hasMessageNotContaining(curta);
    }

    @Test
    void chaveQueNaoEBase64DeveFalhar() {
        assertThatThrownBy(() -> com("cid", "segredo", "http://x", "isto não é base64 !!!"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("base64")
                .hasMessageNotContaining("isto não é");
    }

    @Test
    void toStringNaoDeveExporSegredoNemChaveDeCifra() {
        GoogleCalendarProperties p = ChaveGoogleTeste.properties();

        assertThat(p.toString()).doesNotContain(p.clientSecret()).doesNotContain(p.tokenEncryptionKey());
    }
}
