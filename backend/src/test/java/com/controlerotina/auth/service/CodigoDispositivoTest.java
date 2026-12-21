package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class CodigoDispositivoTest {

    private static final Pattern FORMATO = Pattern.compile("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{4}-[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{4}");

    @Test
    void deveGerarUserCodeNoFormatoXXXXHifenXXXX() {
        assertThat(CodigoDispositivo.gerarUserCode()).matches(FORMATO);
    }

    @Test
    void naoDeveGerarUserCodeComCaracteresAmbiguos() {
        for (int i = 0; i < 500; i++) {
            assertThat(CodigoDispositivo.gerarUserCode()).doesNotContainPattern("[01OIL]");
        }
    }

    @Test
    void deveGerarDeviceCodeOpacoBase64UrlDe32Bytes() {
        String device = CodigoDispositivo.gerarDeviceCode();

        assertThat(device).hasSize(43).matches("[A-Za-z0-9_-]{43}");
    }

    @Test
    void naoDeveRepetirDeviceCodeEmMilGeracoes() {
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            vistos.add(CodigoDispositivo.gerarDeviceCode());
        }
        assertThat(vistos).hasSize(1000);
    }

    @Test
    void deveNormalizarMinusculasESemHifenParaOMesmoCodigo() {
        assertThat(CodigoDispositivo.normalizarUserCode("wdjbmjht")).isEqualTo("WDJBMJHT");
        assertThat(CodigoDispositivo.normalizarUserCode("WDJB-MJHT")).isEqualTo("WDJBMJHT");
        assertThat(CodigoDispositivo.normalizarUserCode("  wdjb-mjht ")).isEqualTo("WDJBMJHT");
    }

    @Test
    void deveDevolverVazioQuandoUserCodeNuloOuEmBranco() {
        assertThat(CodigoDispositivo.normalizarUserCode(null)).isEmpty();
        assertThat(CodigoDispositivo.normalizarUserCode("   ")).isEmpty();
    }

    @Test
    void deveGerarMesmoHashParaAsDuasFormasDigitadasDoUserCode() {
        assertThat(CodigoDispositivo.hashUserCode("wdjbmjht"))
                .isEqualTo(CodigoDispositivo.hashUserCode("WDJB-MJHT"));
    }

    @Test
    void deveGerarHashSha256HexEstavelENuncaOTextoEmClaro() {
        String hash = CodigoDispositivo.hashUserCode("WDJB-MJHT");

        assertThat(hash).hasSize(64).matches("[0-9a-f]{64}").doesNotContain("WDJB");
        assertThat(CodigoDispositivo.hashUserCode("WDJB-MJHT")).isEqualTo(hash);
        assertThat(CodigoDispositivo.hashUserCode("WDJB-MJHU")).isNotEqualTo(hash);
    }

    @Test
    void deveHashearDeviceCodeComOMesmoSha256DoTokenOpaco() {
        assertThat(CodigoDispositivo.hashDeviceCode("abc")).isEqualTo(TokenOpaco.hash("abc"));
    }

    @Test
    void deveFormatarUserCodeNormalizadoComHifen() {
        assertThat(CodigoDispositivo.formatarUserCode("WDJBMJHT")).isEqualTo("WDJB-MJHT");
    }
}
