package com.controlerotina.mobile.estado

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IntroFocoSessaoTest {
    @Test
    fun pedidoDeTituloLigaFocavelAntesDoFoco() {
        val depois = pedirFocoIntroducao(EstadoIntroFoco())
        assertTrue(depois.focavel)
        assertFalse(depois.recebeuFoco)
    }

    @Test
    fun depoisDeReceberFocoEZerarPendenteContinuaFocavel() {
        val comFoco = introMudouFoco(pedirFocoIntroducao(EstadoIntroFoco()), focado = true)
        assertTrue(comFoco.focavel)
        assertTrue(comFoco.recebeuFoco)
    }

    @Test
    fun perderFocoDepoisDeReceberDesligaFocavel() {
        val comFoco = introMudouFoco(pedirFocoIntroducao(EstadoIntroFoco()), focado = true)
        val semFoco = introMudouFoco(comFoco, focado = false)
        assertFalse(semFoco.focavel)
        assertFalse(semFoco.recebeuFoco)
    }

    @Test
    fun perderFocoAntesDeReceberNaoDesliga() {
        val pedido = pedirFocoIntroducao(EstadoIntroFoco())
        val ainda = introMudouFoco(pedido, focado = false)
        assertTrue(ainda.focavel)
        assertFalse(ainda.recebeuFoco)
    }

    @Test
    fun fallbackSemBotaoTambemPedeFocoNaIntroducao() {
        assertTrue(deveFocarIntroducao("titulo", botaoPresente = false))
        assertTrue(deveFocarIntroducao("sessao-ausente", botaoPresente = false))
    }

    @Test
    fun botaoPresenteNaoPedeFocoNaIntroducao() {
        assertFalse(deveFocarIntroducao("sessao-b", botaoPresente = true))
    }

    @Test
    fun estadoInicialNaoEFocavel() {
        assertEquals(EstadoIntroFoco(focavel = false, recebeuFoco = false), EstadoIntroFoco())
        assertFalse(EstadoIntroFoco().focavel)
    }
}
