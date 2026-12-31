package com.controlerotina.mobile.estado

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SeletorMetasTextosTest {
    @Test
    fun seletorUsaOsTextosDeMetas() {
        assertEquals("Metas", SELETOR_METAS_TITULO)
        assertEquals("Escolher metas", SELETOR_METAS_BOTAO)
        assertEquals("Nenhuma meta ativa. Crie no site.", SELETOR_METAS_VAZIO)
        assertEquals("Meta indisponível", META_INDISPONIVEL)
    }

    @Test
    fun nenhumTextoDoSeletorUsaONomeAntigo() {
        val textos = listOf(SELETOR_METAS_TITULO, SELETOR_METAS_BOTAO, SELETOR_METAS_VAZIO, META_INDISPONIVEL)
        assertFalse(textos.any { it.contains("objetivo", ignoreCase = true) })
    }
}
