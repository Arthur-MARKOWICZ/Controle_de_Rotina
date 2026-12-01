package com.controlerotina.mobile.dominio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConclusaoAnimacaoTest {
    // ---- resultadoConclusaoHabito ----

    @Test
    fun deveRetornarParcialComRotuloQuandoMinutosAbaixoDaMeta() {
        val r = resultadoConclusaoHabito(25, 30)
        assertEquals(StatusConclusaoHabito.PARCIAL, r.status)
        assertEquals("Parcial 25/30 min", r.rotulo)
    }

    @Test
    fun deveRetornarMetaBatidaNoLimiteExato() {
        val r = resultadoConclusaoHabito(30, 30)
        assertEquals(StatusConclusaoHabito.META, r.status)
        assertEquals("Meta batida", r.rotulo)
    }

    @Test
    fun deveRetornarMetaBatidaQuandoMinutosSuperamAMeta() {
        val r = resultadoConclusaoHabito(60, 30)
        assertEquals(StatusConclusaoHabito.META, r.status)
        assertEquals("Meta batida", r.rotulo)
    }

    @Test
    fun deveRetornarMetaBatidaComDuracaoEMinutosUm() {
        assertEquals(StatusConclusaoHabito.META, resultadoConclusaoHabito(1, 1).status)
    }

    @Test
    fun naoDeveMostrarOExcedenteNoRotulo() {
        assertFalse("60" in resultadoConclusaoHabito(60, 30).rotulo)
    }

    @Test
    fun deveLancarIllegalArgumentQuandoMinutosZero() {
        assertFailsWith<IllegalArgumentException> { resultadoConclusaoHabito(0, 30) }
    }

    @Test
    fun deveLancarIllegalArgumentQuandoMinutosNegativos() {
        assertFailsWith<IllegalArgumentException> { resultadoConclusaoHabito(-5, 30) }
    }

    @Test
    fun deveLancarIllegalArgumentQuandoDuracaoZeroOuNegativa() {
        assertFailsWith<IllegalArgumentException> { resultadoConclusaoHabito(10, 0) }
        assertFailsWith<IllegalArgumentException> { resultadoConclusaoHabito(10, -30) }
    }

    // ---- semMovimento ----

    @Test
    fun deveManterMovimentoComEscalaNormal() {
        assertFalse(semMovimento(1f))
    }

    @Test
    fun deveIrDiretoAoEstadoFinalComEscalaZero() {
        assertTrue(semMovimento(0f))
    }

    @Test
    fun naoDeveRemoverMovimentoSemInformacaoDeEscala() {
        assertFalse(semMovimento(null))
    }

    @Test
    fun naoDeveRemoverMovimentoComEscalaPequenaMasPositiva() {
        assertFalse(semMovimento(0.01f))
        assertFalse(semMovimento(10f))
    }

    @Test
    fun deveLancarIllegalArgumentQuandoEscalaNaN() {
        assertFailsWith<IllegalArgumentException> { semMovimento(Float.NaN) }
    }

    @Test
    fun deveLancarIllegalArgumentQuandoEscalaNegativa() {
        assertFailsWith<IllegalArgumentException> { semMovimento(-1f) }
    }

    @Test
    fun deveLancarIllegalArgumentQuandoEscalaInfinita() {
        assertFailsWith<IllegalArgumentException> { semMovimento(Float.POSITIVE_INFINITY) }
    }

    // ---- quadroDaConclusao / pontosDoCheck ----

    @Test
    fun deveComecarParadoENoFimTerTudoCompleto() {
        val ini = quadroDaConclusao(0f, parcial = false, comGanho = true)
        assertEquals(QuadroConclusao(0f, 0f, 1f, 0f, 0f), ini)
        val fim = quadroDaConclusao(DURACAO_CONCLUSAO_MS.toFloat(), parcial = false, comGanho = true)
        assertEquals(QuadroConclusao(1f, 1f, 1f, 1f, 1f), fim)
    }

    @Test
    fun deveEscalarOCardAcimaDeUmNoPicoDoPopEVoltarAUm() {
        val pico = quadroDaConclusao(370f, parcial = false, comGanho = false).pop
        assertTrue(pico > 1.029f && pico <= 1.03f)
        assertEquals(1f, quadroDaConclusao(100f, false, false).pop)
        assertEquals(1f, quadroDaConclusao(DURACAO_CONCLUSAO_MS.toFloat(), false, false).pop)
    }

    @Test
    fun naoDeveTerAnelNoParcialNemSubidaSemGanho() {
        val q = quadroDaConclusao(900f, parcial = true, comGanho = false)
        assertEquals(0f, q.anel)
        assertEquals(0f, q.subida)
        assertTrue(q.varredura == 1f && q.check == 1f)
    }

    @Test
    fun deveManterOsProgressosDentroDeZeroAUmDepoisDoFim() {
        val q = quadroDaConclusao(5000f, parcial = false, comGanho = true)
        assertEquals(QuadroConclusao(1f, 1f, 1f, 1f, 1f), q)
    }

    @Test
    fun deveLancarIllegalArgumentQuandoTempoNegativoOuNaN() {
        assertFailsWith<IllegalArgumentException> { quadroDaConclusao(-1f, false, false) }
        assertFailsWith<IllegalArgumentException> { quadroDaConclusao(Float.NaN, false, false) }
    }

    @Test
    fun deveDesenharOCheckEmDoisTrechos() {
        assertTrue(pontosDoCheck(0f).isEmpty())
        assertEquals(2, pontosDoCheck(0.2f).size)
        val completo = pontosDoCheck(1f)
        assertEquals(3, completo.size)
        assertEquals(8f to -6f, completo.last())
    }

    @Test
    fun deveLancarIllegalArgumentQuandoProgressoDoCheckForaDeZeroAUm() {
        assertFailsWith<IllegalArgumentException> { pontosDoCheck(-0.1f) }
        assertFailsWith<IllegalArgumentException> { pontosDoCheck(1.1f) }
    }
}
