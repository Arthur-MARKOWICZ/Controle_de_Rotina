package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DispositivoResumoTest {

    @Test
    void deveResumirChromeNoWindows() {
        assertThat(DispositivoResumo.de(null,
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36"))
                .isEqualTo("Chrome no Windows");
    }

    @Test
    void devePreferirXClienteAndroidValido() {
        assertThat(DispositivoResumo.de("android/0.1.0", "Mozilla/5.0 Chrome/120.0.0.0"))
                .isEqualTo("App Android");
    }

    @Test
    void deveIgnorarXClienteInvalidoEUsarUserAgent() {
        assertThat(DispositivoResumo.de("ios/1.0",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36"))
                .isEqualTo("Chrome no Windows");
    }

    @Test
    void deveIgnorarXClienteLongo() {
        String longo = "android/" + "a".repeat(80);
        assertThat(DispositivoResumo.de(longo, null)).isNull();
    }

    @Test
    void deveReconhecerEdgeAntesDeChrome() {
        assertThat(DispositivoResumo.de(null,
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36 Edg/120.0.0.0"))
                .isEqualTo("Edge no Windows");
    }

    @Test
    void deveDevolverNuloQuandoNadaReconhecido() {
        assertThat(DispositivoResumo.de(null, "curl/8.0")).isNull();
        assertThat(DispositivoResumo.de("  ", null)).isNull();
    }

    @Test
    void deveReconhecerOperaSamsungFirefoxESafari() {
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 Windows OPR/90.0")).isEqualTo("Opera no Windows");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 Linux SamsungBrowser/20.0")).isEqualTo("Samsung Internet no Linux");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0"))
                .isEqualTo("Firefox no Linux");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Safari/605.1.15"))
                .isEqualTo("Safari no macOS");
    }

    @Test
    void deveResumirSoSistemaOuSoNavegador() {
        assertThat(DispositivoResumo.de(null, "CustomAgent iPad")).isEqualTo("Navegador no iPad");
        assertThat(DispositivoResumo.de(null, "Chrome/120.0.0.0")).isEqualTo("Chrome");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 (X11; CrOS x86_64) Chrome/120.0.0.0")).isEqualTo("Chrome no ChromeOS");
    }

    @Test
    void deveIgnorarXClienteEmBranco() {
        assertThat(DispositivoResumo.clienteAndroidValido("")).isFalse();
        assertThat(DispositivoResumo.clienteAndroidValido("android/")).isFalse();
    }

    @Test
    void deveResumirSafariNoIphone() {
        assertThat(DispositivoResumo.de(null,
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"))
                .isEqualTo("Safari no iPhone");
    }

    @Test
    void deveIgnorarUserAgentEmBranco() {
        assertThat(DispositivoResumo.de(null, "   ")).isNull();
    }

    @Test
    void deveCortarUserAgentMaiorQue512AntesDeResumir() {
        String ua = "Chrome/120.0.0.0 Windows " + "x".repeat(600);
        assertThat(DispositivoResumo.de(null, ua)).isEqualTo("Chrome no Windows");
        String soNoFim = "x".repeat(520) + " Chrome/120.0.0.0 Windows";
        assertThat(DispositivoResumo.de(null, soNoFim)).isNull();
    }

    @Test
    void deveReconhecerOperaFirefoxIosChromeIosAndroidEMacintosh() {
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 Windows Opera/9.80")).isEqualTo("Opera no Windows");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) FxiOS/120.0"))
                .isEqualTo("Firefox no iPhone");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) CriOS/120.0.0.0"))
                .isEqualTo("Chrome no iPhone");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 (Linux; Android 14) Chrome/120.0.0.0"))
                .isEqualTo("Chrome no Android");
        assertThat(DispositivoResumo.de(null, "Mozilla/5.0 (Macintosh) Safari/605.1.15")).isEqualTo("Safari no macOS");
    }
}
