package com.controlerotina.mobile.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class UrlWebTest {

    @Test
    fun usaAOrigemDaApiQuandoNaoHaWebBaseUrl() {
        assertEquals("https://rotina.exemplo.com/esqueci-senha", urlEsqueciSenha("https://rotina.exemplo.com"))
    }

    @Test
    fun webBaseUrlTemPrecedenciaSobreAApi() {
        assertEquals(
            "http://10.0.2.2:5173/esqueci-senha",
            urlEsqueciSenha("http://10.0.2.2:8080", "http://10.0.2.2:5173"),
        )
    }

    @Test
    fun ignoraBarraFinalECaminhoDaBase() {
        assertEquals("https://x.com/esqueci-senha", urlEsqueciSenha("https://x.com/"))
        assertEquals("https://x.com/esqueci-senha", urlEsqueciSenha("https://x.com/api/v1"))
    }

    @Test
    fun preservaPortaEEsquema() {
        assertEquals("http://192.168.0.10:8080/esqueci-senha", urlEsqueciSenha("http://192.168.0.10:8080"))
    }

    @Test
    fun webBaseUrlEmBrancoCaiNaApi() {
        assertEquals("https://x.com/esqueci-senha", urlEsqueciSenha("https://x.com", "   "))
    }

    @Test
    fun removeEspacosAoRedor() {
        assertEquals("https://x.com/esqueci-senha", urlEsqueciSenha("  https://x.com  "))
    }

    @Test
    fun baseSemEsquemaNaoQuebraENaoDuplicaBarra() {
        assertEquals("x.com/esqueci-senha", urlEsqueciSenha("x.com/"))
    }

    @Test
    fun descartaQueryEFragmentoDaBase() {
        assertEquals("https://x.com/esqueci-senha", urlEsqueciSenha("https://x.com?a=1#b"))
    }
}
