package com.controlerotina.mobile.ui

import androidx.compose.ui.geometry.Offset
import com.controlerotina.mobile.dominio.StatusConclusaoHabito
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConclusaoCoresTest {
    @Test
    fun deveUsarVerdeDaPaletaNaMetaBatida() {
        val c = coresDaConclusao(parcial = false, p = PaletaClara)
        assertEquals(PaletaClara.sucesso, c.traco)
        assertEquals(PaletaClara.sucessoFundo, c.faixa)
        assertEquals(PaletaClara.xp, c.xpTexto)
        assertEquals(PaletaClara.xpSoft, c.xpFundo)
    }

    @Test
    fun deveUsarAmbarDaPaletaNoParcial() {
        val c = coresDaConclusao(parcial = true, p = PaletaEscura)
        assertEquals(PaletaEscura.aviso, c.traco)
        assertEquals(PaletaEscura.avisoFundo, c.faixa)
    }

    @Test
    fun deveTrocarDeCoresAoMudarOTema() {
        assertNotEquals(coresDaConclusao(true, PaletaClara).traco, coresDaConclusao(true, PaletaEscura).traco)
    }

    @Test
    fun deveManterContrasteLegivelDoSeloParcialNosDoisTemas() {
        for (p in listOf(PaletaClara, PaletaEscura)) {
            val c = coresDaConclusao(true, p)
            assertTrue(contraste(c.traco, c.faixa) >= 4.5, "contraste do selo parcial: ${contraste(c.traco, c.faixa)}")
        }
    }

    @Test
    fun deveManterContrasteLegivelDoSeloMetaNosDoisTemas() {
        for (p in listOf(PaletaClara, PaletaEscura)) {
            val c = coresDaConclusao(false, p)
            assertTrue(contraste(c.traco, c.faixa) >= 4.5)
        }
    }

    @Test
    fun deveMontarSeloDeMetaBatidaComADuracaoDoHabito() {
        val selo = seloDaConclusao(30)
        assertEquals(StatusConclusaoHabito.META, selo?.status)
        assertEquals("Meta batida", selo?.rotulo)
    }

    @Test
    fun naoDeveMontarSeloQuandoDuracaoInvalida() {
        assertNull(seloDaConclusao(0))
        assertNull(seloDaConclusao(-5))
    }

    @Test
    fun deveTransladarOCheckParaOCentroEEscalarPelaDensidade() {
        val pontos = tracoDoCheck(1f, Offset(100f, 50f), 2f)
        assertEquals(Offset(100f - 14f, 50f), pontos.first())
        assertEquals(Offset(100f + 16f, 50f - 12f), pontos.last())
    }

    @Test
    fun naoDeveTerPontosQuandoOCheckAindaNaoComecou() {
        assertTrue(tracoDoCheck(0f, Offset(10f, 10f), 1f).isEmpty())
    }

    @Test
    fun deveLancarIllegalArgumentQuandoProgressoDoCheckInvalido() {
        assertFailsWith<IllegalArgumentException> { tracoDoCheck(2f, Offset.Zero, 1f) }
    }

    @Test
    fun deveVibrarSoQuandoOSinalSubiu() {
        assertTrue(deveVibrar(2, 1))
        assertEquals(false, deveVibrar(1, 1))
        assertEquals(false, deveVibrar(0, 3))
    }

    @Test
    fun deveMostrarOXpFlutuanteSoNaSubidaComGanho() {
        assertTrue(xpFlutuanteVisivel(true, 25, 0.5f))
        assertEquals(false, xpFlutuanteVisivel(true, null, 0.5f))
        assertEquals(false, xpFlutuanteVisivel(false, 25, 0.5f))
        assertEquals(false, xpFlutuanteVisivel(true, 25, 0f))
        assertEquals(false, xpFlutuanteVisivel(true, 25, 1f))
    }

    @Test
    fun deveSubirOXpEMostrarOAnelSoNoMeioDoCaminho() {
        assertEquals(-14, deslocamentoDoXp(0.5f, 28f))
        assertEquals(0, deslocamentoDoXp(0f, 28f))
        assertTrue(anelVisivel(0.5f))
        assertEquals(false, anelVisivel(0f))
        assertEquals(false, anelVisivel(1f))
    }
}
