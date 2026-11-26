package com.controlerotina.integracao.github.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.controlerotina.integracao.github.ChavesGithubTeste;
import com.controlerotina.integracao.github.GithubAppProperties;

class ChavePrivadaGithubTest {

    @Test
    void deveLerChavePkcs8Valida() {
        assertThat(ChavePrivadaGithub.ler(ChavesGithubTeste.pemPkcs8()).getModulus())
                .isEqualTo(ChavesGithubTeste.publica().getModulus());
    }

    @Test
    void deveAceitarQuebraDeLinhaLiteralDeVariavelDeAmbiente() {
        String umaLinha = ChavesGithubTeste.pemPkcs8().replace("\n", "\\n");

        assertThat(ChavePrivadaGithub.ler(umaLinha).getModulus()).isEqualTo(ChavesGithubTeste.publica().getModulus());
    }

    @Test
    void deveIgnorarEspacosELinhasEmBrancoNasPontas() {
        String comSobras = "\n   \n" + ChavesGithubTeste.pemPkcs8() + "\n\n  ";

        assertThat(ChavePrivadaGithub.ler(comSobras).getModulus()).isEqualTo(ChavesGithubTeste.publica().getModulus());
    }

    @Test
    void configuracaoVaziaDeveDeixarIntegracaoIndisponivelSemErro() {
        GithubAppProperties vazia = new GithubAppProperties("", "", "", null, null);
        GithubAppProperties semChave = new GithubAppProperties("1", "app", "  ", null, null);

        assertThat(vazia.disponivel()).isFalse();
        assertThat(semChave.disponivel()).isFalse();
        assertThat(vazia.apiUrlOuPadrao()).isEqualTo(GithubAppProperties.API_URL_PADRAO);
    }

    @Test
    void deveRecusarChavePkcs1ComInstrucaoDeConversao() {
        String pkcs1 = "-----BEGIN RSA PRIVATE KEY-----\nMIIEow==\n-----END RSA PRIVATE KEY-----";

        assertThatThrownBy(() -> ChavePrivadaGithub.ler(pkcs1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PKCS#1")
                .hasMessageContaining("openssl pkcs8 -topk8 -nocrypt");
    }

    @Test
    void deveRecusarBase64Corrompido() {
        String corrompido = "-----BEGIN PRIVATE KEY-----\n@@@não-é-base64@@@\n-----END PRIVATE KEY-----";

        assertThatThrownBy(() -> ChavePrivadaGithub.ler(corrompido))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("não é uma chave RSA PKCS#8");
    }

    @Test
    void deveRecusarChaveQueNaoERsa() {
        String ec = ChavesGithubTeste.pem(ChavesGithubTeste.gerar("EC", 256));

        assertThatThrownBy(() -> ChavePrivadaGithub.ler(ec))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("não é uma chave RSA PKCS#8");
    }

    @Test
    void deveRecusarTextoQueNaoEPem() {
        assertThatThrownBy(() -> ChavePrivadaGithub.ler("chave-qualquer"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("não é um PEM PKCS#8");
    }
}
