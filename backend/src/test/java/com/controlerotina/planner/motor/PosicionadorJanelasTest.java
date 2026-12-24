package com.controlerotina.planner.motor;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.controlerotina.planner.motor.PosicionadorJanelas.Trecho;

class PosicionadorJanelasTest {

    private static Trecho t(String inicio, String fim) {
        return new Trecho(LocalTime.parse(inicio), LocalTime.parse(fim));
    }

    private static LocalTime h(String hora) {
        return LocalTime.parse(hora);
    }

    @Test
    void deveEmpilharBlocosNaOrdemDentroDaJanela() {
        assertThat(PosicionadorJanelas.posicionar(List.of(t("19:00", "22:00")), List.of(), List.of(90, 60)))
                .containsExactly(h("19:00"), h("20:30"));
    }

    @Test
    void devePreencherAJanelaSeguinteQuandoNaoCabeNaPrimeira() {
        List<Trecho> janelas = List.of(t("07:00", "08:00"), t("19:00", "22:00"));

        // o segundo volta ao espaço que ficou na primeira janela (first-fit)
        assertThat(PosicionadorJanelas.posicionar(janelas, List.of(), List.of(90, 60)))
                .containsExactly(h("19:00"), h("07:00"));
    }

    @Test
    void deveDevolverNuloParaOQueNaoCabeInteiroSemAfetarOsDemais() {
        List<Trecho> janelas = List.of(t("07:00", "08:00"), t("19:00", "20:00"));

        assertThat(PosicionadorJanelas.posicionar(janelas, List.of(), List.of(90, 30)))
                .containsExactly(null, h("07:00"));
    }

    @Test
    void naoDeveUsarTrechosJaOcupados() {
        assertThat(PosicionadorJanelas.posicionar(
                List.of(t("19:00", "22:00")), List.of(t("20:00", "21:00"), t("19:00", "19:30")), List.of(60, 30)))
                .containsExactly(h("21:00"), h("19:30"));
    }

    @Test
    void semJanelaNenhumBlocoRecebeHorario() {
        assertThat(PosicionadorJanelas.posicionar(List.of(), List.of(), List.of(30, 60))).containsExactly(null, null);
    }

    @Test
    void semBlocosDeveDevolverListaVazia() {
        assertThat(PosicionadorJanelas.posicionar(List.of(t("19:00", "22:00")), List.of(), List.of())).isEmpty();
    }

    @Test
    void deveAceitarBlocoDoTamanhoExatoDaJanelaERejeitarUmMinutoAMais() {
        List<Trecho> janelas = List.of(t("22:00", "23:59"));

        assertThat(PosicionadorJanelas.posicionar(janelas, List.of(), List.of(119))).containsExactly(h("22:00"));
        assertThat(PosicionadorJanelas.posicionar(janelas, List.of(), List.of(120))).containsExactly((LocalTime) null);
    }

    @Test
    void deveDividirNosEspacosLivresEmOrdem() {
        List<Trecho> janelas = List.of(t("07:00", "08:00"), t("19:00", "20:00"));

        assertThat(PosicionadorJanelas.dividir(janelas, List.of(), 90))
                .containsExactly(t("07:00", "08:00"), t("19:00", "19:30"));
    }

    @Test
    void naoDeveDividirQuandoAUltimaParteTeriaMenosDe30Min() {
        List<Trecho> janelas = List.of(t("07:00", "07:30"), t("19:00", "19:30"));

        assertThat(PosicionadorJanelas.dividir(janelas, List.of(), 59)).isEmpty();
    }

    @Test
    void naoDeveDividirQuandoOEspacoLivreEInsuficiente() {
        assertThat(PosicionadorJanelas.dividir(
                List.of(t("07:00", "08:00")), List.of(t("07:00", "07:30")), 60)).isEmpty();
        assertThat(PosicionadorJanelas.dividir(List.of(), List.of(), 90)).isEmpty();
    }

    @Test
    void deveDividirSempreQueExistirParticaoMesmoSemPreencherOPrimeiroEspaco() {
        // 90 + 60 livres e bloco de 100: preencher o primeiro deixaria 10, abaixo do piso
        assertThat(PosicionadorJanelas.dividir(List.of(t("07:00", "08:30"), t("19:00", "20:00")), List.of(), 100))
                .containsExactly(t("07:00", "08:10"), t("19:00", "19:30"));
        // as partes seguem a ordem dos espaços, inclusive o de 30
        assertThat(PosicionadorJanelas.dividir(
                List.of(t("06:00", "06:30"), t("07:00", "08:00"), t("19:00", "20:00")), List.of(), 90))
                .containsExactly(t("06:00", "06:30"), t("07:00", "08:00"));
        assertThat(PosicionadorJanelas.dividir(
                List.of(t("06:00", "06:30"), t("07:00", "08:00"), t("19:00", "20:00")), List.of(), 120))
                .containsExactly(t("06:00", "06:30"), t("07:00", "08:00"), t("19:00", "19:30"));
    }

    @Test
    void janelasEncostadasDevemFormarUmUnicoEspaco() {
        assertThat(PosicionadorJanelas.posicionar(
                List.of(t("19:00", "20:00"), t("18:00", "19:00")), List.of(), List.of(90)))
                .containsExactly(h("18:00"));
    }
}
