package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.dominio.DestinoLembrete
import com.controlerotina.mobile.estado.Aba
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class RegrasPlataformaTest {

    // ---- notificacaoPermitida ----

    @Test
    fun devePermitirNoAndroid13ComPermissaoENotificacoesAtivas() {
        assertTrue(notificacaoPermitida(sdk = 34, permissaoConcedida = true, notificacoesAtivas = true))
    }

    @Test
    fun devePermitirNoAndroid12SemPermissaoDeTempoDeExecucao() {
        assertTrue(notificacaoPermitida(sdk = 31, permissaoConcedida = false, notificacoesAtivas = true))
    }

    @Test
    fun naoDevePermitirNoAndroid13SemPermissao() {
        assertFalse(notificacaoPermitida(sdk = 33, permissaoConcedida = false, notificacoesAtivas = true))
    }

    @Test
    fun naoDevePermitirQuandoUsuarioBloqueouNasConfiguracoesMesmoComPermissao() {
        assertFalse(notificacaoPermitida(sdk = 34, permissaoConcedida = true, notificacoesAtivas = false))
        assertFalse(notificacaoPermitida(sdk = 31, permissaoConcedida = false, notificacoesAtivas = false))
    }

    // ---- precisaDialogoDePermissao ----

    @Test
    fun devePedirDialogoNoAndroid13SemPermissao() {
        assertTrue(precisaDialogoDePermissao(sdk = 33, permissaoConcedida = false))
    }

    @Test
    fun naoDevePedirDialogoNoAndroid12OuComPermissaoJaConcedida() {
        assertFalse(precisaDialogoDePermissao(sdk = 32, permissaoConcedida = false))
        assertFalse(precisaDialogoDePermissao(sdk = 35, permissaoConcedida = true))
    }

    // ---- atrasoAte ----

    @Test
    fun deveCalcularAtrasoAteOHorario() {
        val agora = Instant.parse("2026-11-14T10:00:00Z")
        assertEquals(60.minutes, atrasoAte(Instant.parse("2026-11-14T11:00:00Z"), agora))
    }

    @Test
    fun atrasoDeHorarioJaPassadoDeveSerZero() {
        val agora = Instant.parse("2026-11-14T10:00:00Z")
        assertEquals(Duration.ZERO, atrasoAte(Instant.parse("2026-11-14T09:59:00Z"), agora))
        assertEquals(Duration.ZERO, atrasoAte(agora, agora))
    }

    // ---- destino ----

    @Test
    fun deveMapearExtraDaNotificacaoParaAAbaCerta() {
        assertEquals(Aba.PLANO, abaDoDestino(destinoDoExtra("PLANO")!!))
        assertEquals(Aba.TAREFAS, abaDoDestino(destinoDoExtra("TAREFAS")!!))
        assertEquals(Aba.HABITOS, abaDoDestino(destinoDoExtra("HABITOS")!!))
    }

    @Test
    fun deveManterIdsAntigosEUmIdPorHorarioDeHabitos() {
        assertEquals(1001, com.controlerotina.mobile.dominio.TipoLembrete.RESUMO.let { com.controlerotina.mobile.dominio.Notificacao(it, "t", "x", DestinoLembrete.PLANO).id })
        assertEquals(1002, com.controlerotina.mobile.dominio.Notificacao(com.controlerotina.mobile.dominio.TipoLembrete.PRAZO, "t", "x", DestinoLembrete.TAREFAS).id)
        val ids = listOf(LocalTime(12, 0), LocalTime(18, 0), LocalTime(0, 0)).map { com.controlerotina.mobile.dominio.idNotificacaoHabitos(it) }
        assertEquals(listOf(10720, 11080, 10000), ids)
        assertEquals(3, ids.toSet().size)
    }

    @Test
    fun deveNomearTrabalhoPorHorarioELerEntradaDoWorker() {
        assertEquals("lembrete-habitos-0905", nomeTrabalhoHabitos(LocalTime(9, 5)))
        assertEquals(LocalTime(9, 5), horaDoTrabalho(entradaTrabalhoHabitos(LocalTime(9, 5))))
    }

    @Test
    fun deveIgnorarEntradaInvalidaDoWorker() {
        assertNull(horaDoTrabalho(null))
        assertNull(horaDoTrabalho("2560"))
        assertNull(horaDoTrabalho("18:0"))
    }

    @Test
    fun deveIgnorarExtraAusenteDesconhecidoOuComCaixaDiferente() {
        assertNull(destinoDoExtra(null))
        assertNull(destinoDoExtra(""))
        assertNull(destinoDoExtra("habitos"))
        assertNull(destinoDoExtra("plano"))
        assertEquals(DestinoLembrete.PLANO, destinoDoExtra("PLANO"))
    }

    // ---- rotaDoTrabalho / ids de hábitos ----

    @Test
    fun deveRotearHoraValidaParaHabitos() {
        assertEquals(RotaTrabalho.Habitos(LocalTime(18, 0)), rotaDoTrabalho("1800", null))
    }

    @Test
    fun deveRotearTipoConhecidoParaLembrete() {
        assertEquals(RotaTrabalho.Lembrete(com.controlerotina.mobile.dominio.TipoLembrete.PRAZO), rotaDoTrabalho(null, "PRAZO"))
    }

    @Test
    fun horaDeHabitosTemPrioridadeSobreTipo() {
        assertEquals(RotaTrabalho.Habitos(LocalTime(9, 5)), rotaDoTrabalho("0905", "RESUMO"))
    }

    @Test
    fun deveIgnorarExtrasAusentesOuMalformados() {
        assertEquals(RotaTrabalho.Ignorar, rotaDoTrabalho(null, null))
        assertEquals(RotaTrabalho.Ignorar, rotaDoTrabalho("2560", "inexistente"))
    }

    @Test
    fun horaInvalidaCaiParaOTipoQuandoExiste() {
        assertEquals(RotaTrabalho.Lembrete(com.controlerotina.mobile.dominio.TipoLembrete.RESUMO), rotaDoTrabalho("abcd", "RESUMO"))
    }

    @Test
    fun deveReconhecerIdsDeHabitosNosLimitesDaFaixa() {
        assertTrue(com.controlerotina.mobile.dominio.ehIdNotificacaoHabitos(10000))
        assertTrue(com.controlerotina.mobile.dominio.ehIdNotificacaoHabitos(11439))
        assertEquals(11439, com.controlerotina.mobile.dominio.idNotificacaoHabitos(LocalTime(23, 59)))
    }

    @Test
    fun naoDeveReconhecerIdsForaDaFaixaDeHabitos() {
        listOf(1001, 1002, 9999, 11440, Int.MAX_VALUE).forEach {
            assertFalse(com.controlerotina.mobile.dominio.ehIdNotificacaoHabitos(it), "id $it")
        }
    }

    @Test
    fun deveGerarUriEstavelEUnicaPorChaveDeAvisoDeHabito() {
        assertEquals("rotina://habito/h1/2026-11-13/10", uriDoAlarmeHabito("h1|2026-11-13|10"))
        assertEquals(uriDoAlarmeHabito("h1|2026-11-13|10"), uriDoAlarmeHabito("h1|2026-11-13|10"))
        assertTrue(uriDoAlarmeHabito("h1|2026-11-13|10") != uriDoAlarmeHabito("h1|2026-11-13|0"))
        assertTrue(uriDoAlarmeHabito("h1|2026-11-13|10") != uriDoAlarmeHabito("h2|2026-11-13|10"))
    }

    @Test
    fun deveAbrirAAbaHabitosPeloDestinoHabitos() {
        assertEquals(Aba.HABITOS, abaDoDestino(DestinoLembrete.HABITOS))
    }

    @Test
    fun deveNaoTerAtrasoNegativoParaAlarmeNoPassado() {
        val agora = Instant.parse("2026-11-13T10:00:00Z")
        assertEquals(Duration.ZERO, atrasoAte(Instant.parse("2026-11-13T09:00:00Z"), agora))
        assertEquals(10.minutes, atrasoAte(Instant.parse("2026-11-13T10:10:00Z"), agora))
    }
}
