package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.SessaoConta
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessoesContaFormatacaoTest {
    @Test
    fun nomeAusenteViraDispositivoNaoIdentificado() {
        assertEquals("Dispositivo não identificado", nomeDispositivoSessao(null))
        assertEquals("App Android", nomeDispositivoSessao("App Android"))
    }

    @Test
    fun renovacaoRecenteUsaMenosDe15Min() {
        val agora = kotlin.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilliseconds()
        assertEquals(
            "Última renovação: há menos de 15 min",
            textoUltimaRenovacaoSessao("2026-12-30T11:54:00Z", agora),
        )
    }

    @Test
    fun renovacaoEmMinutosEHoras() {
        val agora = kotlin.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilliseconds()
        assertEquals("Última renovação: há 32 min", textoUltimaRenovacaoSessao("2026-12-30T11:28:00Z", agora))
        assertEquals("Última renovação: há 3 h", textoUltimaRenovacaoSessao("2026-12-30T09:00:00Z", agora))
    }

    @Test
    fun semRegistroEDataAntiga() {
        val agora = kotlin.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilliseconds()
        assertEquals("Última renovação: não registrada", textoUltimaRenovacaoSessao(null, agora))
        assertTrue(textoUltimaRenovacaoSessao("2026-12-28T12:00:00Z", agora).startsWith("Última renovação: "))
    }

    @Test
    fun focoAposEncerrarVaiParaAProximaSessao() {
        assertEquals("c", focoAposEncerrarSessao("b", listOf("b", "c", "d")))
    }

    @Test
    fun focoAposEncerrarAUltimaVoltaParaAAnterior() {
        assertEquals("c", focoAposEncerrarSessao("d", listOf("b", "c", "d")))
    }

    @Test
    fun focoAposEncerrarAUnicaOutraVaiParaOTitulo() {
        assertEquals("titulo", focoAposEncerrarSessao("b", listOf("b")))
    }

    @Test
    fun focoAposEncerrarListaVaziaVaiParaOTitulo() {
        assertEquals("titulo", focoAposEncerrarSessao("b", emptyList()))
    }

    @Test
    fun focoAposEncerrarIdAusenteUsaAPrimeiraRestante() {
        assertEquals("c", focoAposEncerrarSessao("b", listOf("c", "d")))
    }

    @Test
    fun focoAposEncerrarPrimeiraDeDuasVaiParaASegunda() {
        assertEquals("c", focoAposEncerrarSessao("b", listOf("b", "c")))
    }

    @Test
    fun focoAposEncerrarDoMeioVaiParaASeguinte() {
        assertEquals("d", focoAposEncerrarSessao("c", listOf("b", "c", "d")))
    }

    @Test
    fun ordenarSessoesContaPoeAtualPrimeiroEDesempataEntrada() {
        val atual = SessaoConta("a", "2026-12-12T11:14:00Z", "2026-12-30T12:00:00Z", "App Android", true)
        val comUso = SessaoConta("b", "2026-12-20T22:02:00Z", "2026-12-30T11:00:00Z", "Chrome", false)
        val antiga = SessaoConta("c", "2026-12-01T10:00:00Z", null, "Firefox", false)
        val nova = SessaoConta("d", "2026-12-20T10:00:00Z", null, "Safari", false)
        assertEquals(
            listOf("a", "b", "d", "c"),
            ordenarSessoesConta(listOf(antiga, comUso, nova, atual)).map { it.id },
        )
    }

    @Test
    fun focoDepoisDeEncerrarComSucessoUsaAProximaAindaPresente() {
        assertEquals("c", focoDepoisDeEncerrarSessao("b", listOf("b", "c"), listOf("c"), true))
    }

    @Test
    fun focoDepoisDeEncerrarComErroMantemOMesmoBotao() {
        assertEquals("b", focoDepoisDeEncerrarSessao("b", listOf("b", "c"), listOf("b", "c"), false))
    }

    @Test
    fun focoDepoisDeEncerrarComErroEItemSumidoUsaAProxima() {
        assertEquals("c", focoDepoisDeEncerrarSessao("b", listOf("b", "c"), listOf("c"), false))
    }

    @Test
    fun focoDepoisDeEncerrarUltimaComSucessoVaiParaOTitulo() {
        assertEquals("titulo", focoDepoisDeEncerrarSessao("b", listOf("b"), emptyList(), true))
    }

    @Test
    fun focoDepoisDeEncerrarCandidatoAusenteCaiParaRestante() {
        assertEquals("d", focoDepoisDeEncerrarSessao("b", listOf("b", "c", "d"), listOf("d"), true))
    }

    @Test
    fun focoDepoisDeEncerrarErroSemItensVaiParaOTitulo() {
        assertEquals("titulo", focoDepoisDeEncerrarSessao("b", listOf("b"), emptyList(), false))
    }

    @Test
    fun ordenarSessoesContaListaVaziaPermaneceVazia() {
        assertEquals(emptyList(), ordenarSessoesConta(emptyList()))
    }

    @Test
    fun idsOutrasSessoesIgnoraASessaoAtual() {
        val atual = SessaoConta("a", "2026-12-12T11:14:00Z", "2026-12-30T12:00:00Z", "App Android", true)
        val outra = SessaoConta("b", "2026-12-20T22:02:00Z", "2026-12-30T11:00:00Z", "Chrome", false)
        assertEquals(listOf("b"), idsOutrasSessoes(listOf(atual, outra)))
    }

    @Test
    fun idsOutrasSessoesListaVaziaDevolveVazio() {
        assertEquals(emptyList(), idsOutrasSessoes(emptyList()))
    }

    @Test
    fun idsOutrasSessoesSoAtualDevolveVazio() {
        val atual = SessaoConta("a", "2026-12-12T11:14:00Z", null, "App Android", true)
        assertEquals(emptyList(), idsOutrasSessoes(listOf(atual)))
    }

    @Test
    fun idsOutrasSessoesMantemAOrdemRecebida() {
        val b = SessaoConta("b", "2026-12-20T22:02:00Z", null, "Chrome", false)
        val c = SessaoConta("c", "2026-12-21T10:00:00Z", null, "Firefox", false)
        assertEquals(listOf("b", "c"), idsOutrasSessoes(listOf(b, c)))
    }

    @Test
    fun idsOutrasSessoesComVariasAtuaisImprovaveisAindaFiltra() {
        val a = SessaoConta("a", "2026-12-12T11:14:00Z", null, "App", true)
        val b = SessaoConta("b", "2026-12-20T22:02:00Z", null, "Chrome", false)
        val c = SessaoConta("c", "2026-12-21T10:00:00Z", null, "Firefox", true)
        assertEquals(listOf("b"), idsOutrasSessoes(listOf(a, b, c)))
    }

    @Test
    fun idsOutrasSessoesSemAtualDevolveTodos() {
        val b = SessaoConta("b", "2026-12-20T22:02:00Z", null, "Chrome", false)
        assertEquals(listOf("b"), idsOutrasSessoes(listOf(b)))
    }

    @Test
    fun idsOutrasSessoesPreservaIdsRepetidosNaOrdem() {
        val b = SessaoConta("b", "2026-12-20T22:02:00Z", null, "Chrome", false)
        val b2 = SessaoConta("b", "2026-12-21T10:00:00Z", null, "Chrome", false)
        assertEquals(listOf("b", "b"), idsOutrasSessoes(listOf(b, b2)))
    }

    @Test
    fun ordenarSessoesContaComUmItemNaoReordena() {
        val atual = SessaoConta("a", "2026-12-12T11:14:00Z", "2026-12-30T12:00:00Z", "App Android", true)
        assertEquals(listOf("a"), ordenarSessoesConta(listOf(atual)).map { it.id })
    }

    @Test
    fun mensagemDeTodasUsaSingular() {
        assertTrue(mensagemEncerrarTodasSessoes(1).startsWith("A outra sessão será encerrada."))
        assertTrue(mensagemEncerrarTodasSessoes(3).contains("As outras 3 sessões"))
    }

    @Test
    fun entrouEmTemPrefixo() {
        assertTrue(textoEntrouEmSessao("2026-12-12T11:14:00Z").startsWith("Entrou em "))
    }

    @Test
    fun isoInvalidoNaoQuebra() {
        assertEquals("Entrou em iso-ruim", textoEntrouEmSessao("iso-ruim"))
        val agora = 0L
        assertEquals("Última renovação: não registrada", textoUltimaRenovacaoSessao("iso-ruim", agora))
    }
}
