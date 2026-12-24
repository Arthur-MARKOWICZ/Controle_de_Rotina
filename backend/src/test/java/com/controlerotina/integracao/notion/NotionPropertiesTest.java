package com.controlerotina.integracao.notion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class NotionPropertiesTest {

    @Test
    void comChaveValidaDeveEstarDisponivelNaApiOficial() {
        NotionProperties p = new NotionProperties(NotionFalso.CHAVE, null);

        assertThat(p.disponivel()).isTrue();
        assertThat(p.apiUrl()).isEqualTo("https://api.notion.com/v1");
    }

    @Test
    void apiUrlInformadaDeveSerRespeitadaSemEspacos() {
        assertThat(new NotionProperties(null, " " + NotionFalso.API + " ").apiUrl()).isEqualTo(NotionFalso.API);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void semChaveDeveFicarIndisponivelSemFalhar(String chave) {
        assertThat(new NotionProperties(chave, "").disponivel()).isFalse();
    }

    @Test
    void chaveQueNaoEBase64DeveImpedirASubida() {
        assertThatThrownBy(() -> new NotionProperties("não é base64!", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_NOTION_TOKEN_ENCRYPTION_KEY");
    }

    @ParameterizedTest
    @ValueSource(ints = {16, 31, 33})
    void chaveDeTamanhoErradoDeveImpedirASubida(int bytes) {
        String chave = Base64.getEncoder().encodeToString(new byte[bytes]);

        assertThatThrownBy(() -> new NotionProperties(chave, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void toStringNaoDeveExporAChave() {
        assertThat(new NotionProperties(NotionFalso.CHAVE, null).toString()).doesNotContain(NotionFalso.CHAVE);
    }
}
