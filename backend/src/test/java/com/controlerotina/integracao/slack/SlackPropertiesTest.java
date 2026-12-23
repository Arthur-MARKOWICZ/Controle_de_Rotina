package com.controlerotina.integracao.slack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class SlackPropertiesTest {

    private static SlackProperties com(String id, String segredo, String uri, String chave) {
        return new SlackProperties(id, segredo, uri, chave, null, null);
    }

    @Test
    void deveFicarDisponivelComOsQuatroValoresPreenchidos() {
        assertThat(ChaveSlackTeste.properties().disponivel()).isTrue();
    }

    @Test
    void tudoVazioNuloOuEmBrancoDeveFicarIndisponivelSemErro() {
        assertThat(com("", "", "", "").disponivel()).isFalse();
        assertThat(com(null, null, null, null).disponivel()).isFalse();
        assertThat(com("  ", " ", "\t", "   ").disponivel()).isFalse();
    }

    @Test
    void urlsDevemTerPadrao() {
        SlackProperties p = com(null, null, null, null);

        assertThat(p.authorizeUrl()).isEqualTo("https://slack.com/oauth/v2/authorize");
        assertThat(p.apiUrl()).isEqualTo("https://slack.com/api");
    }

    @Test
    void soOClientIdPreenchidoDeveFalharSemRevelarValor() {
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
    void toStringNaoDeveExporSegredoNemChave() {
        SlackProperties p = ChaveSlackTeste.properties();

        assertThat(p.toString()).doesNotContain(p.clientSecret()).doesNotContain(p.tokenEncryptionKey());
    }
}
