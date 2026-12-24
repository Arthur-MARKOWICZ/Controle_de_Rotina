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

    @Test
    fun urlAjudaSemSecaoTerminaEmAjuda() {
        assertEquals("https://rotina.exemplo.com/ajuda", urlAjuda("https://rotina.exemplo.com"))
    }

    @Test
    fun urlAjudaComSecaoIncluiAncora() {
        assertEquals("https://x.com/ajuda#tarefas", urlAjuda("https://x.com", secao = "tarefas"))
    }

    @Test
    fun urlAjudaUsaWebBaseUrlQuandoDefinida() {
        assertEquals(
            "http://10.0.2.2:5173/ajuda#plano",
            urlAjuda("http://10.0.2.2:8080", "http://10.0.2.2:5173", "plano"),
        )
    }

    @Test
    fun urlAjudaSecaoEmBrancoOmiteFragmento() {
        assertEquals("https://x.com/ajuda", urlAjuda("https://x.com", secao = "   "))
    }

    @Test
    fun urlAjudaIgnoraBarraFinalEQueryDaBase() {
        assertEquals("https://x.com/ajuda", urlAjuda("https://x.com/?a=1"))
    }

    @Test
    fun urlAjudaBaseSemEsquemaNaoDuplicaBarra() {
        assertEquals("x.com/ajuda#habitos", urlAjuda("x.com/", secao = "habitos"))
    }

    @Test
    fun urlEsqueciSenhaContinuaIgualAposExtrairOrigem() {
        assertEquals("https://x.com/esqueci-senha", urlEsqueciSenha("https://x.com/api"))
    }

    @Test
    fun urlAjudaSecaoNulaEquivaleASemAncora() {
        assertEquals("https://x.com/ajuda", urlAjuda("https://x.com", secao = null))
    }

    @Test
    fun urlAjudaRemoveEspacosDaSecao() {
        assertEquals("https://x.com/ajuda#plano", urlAjuda("https://x.com", secao = "  plano  "))
    }

    @Test
    fun urlAjudaRemoveCerquilhaInicialDaSecao() {
        assertEquals("https://x.com/ajuda#tarefas", urlAjuda("https://x.com", secao = "#tarefas"))
    }

    @Test
    fun urlAjudaRemoveCerquilhaEEspacosDaSecao() {
        assertEquals("https://x.com/ajuda#tarefas", urlAjuda("https://x.com", secao = " #tarefas "))
    }

    @Test
    fun urlAjudaCerquilhaSozinhaOmiteFragmento() {
        assertEquals("https://x.com/ajuda", urlAjuda("https://x.com", secao = "#"))
    }
}
