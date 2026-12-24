package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.BlocoPlano
import com.controlerotina.mobile.api.CapacidadeResolvida
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Texto de horário da tela Hoje e desserialização dos campos de janela. */
class HorarioBlocoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun bloco(extra: String = "") = json.decodeFromString<BlocoPlano>(
        """{"id":"b1","duracaoMinutos":60,"ordem":1,"origem":"TAREFA"$extra}""",
    )

    @Test
    fun blocoComHorarioMostraOHorario() {
        assertEquals("19:00", rotuloHorario(bloco(""","horaInicio":"19:00","foraDaJanela":false""")))
    }

    @Test
    fun meiaNoiteEMostradaComoHorario() {
        assertEquals("00:00", rotuloHorario(bloco(""","horaInicio":"00:00"""")))
    }

    @Test
    fun blocoForaDaJanelaMostraOAviso() {
        assertEquals("Não coube na janela", rotuloHorario(bloco(""","horaInicio":null,"foraDaJanela":true""")))
    }

    @Test
    fun respostaAntigaSemOsCamposNaoMostraNada() {
        val antigo = bloco()

        assertNull(antigo.horaInicio)
        assertEquals(false, antigo.foraDaJanela)
        assertNull(rotuloHorario(antigo))
    }

    @Test
    fun campoDesconhecidoEIgnorado() {
        assertNull(rotuloHorario(bloco(""","podeDividir":true,"campoNovo":1""")))
    }

    @Test
    fun capacidadeResolvidaLeOsMinutosForaDasJanelasComPadraoZero() {
        val base = """"data":"2026-11-12","horas":4,"origem":"SEMANAL""""

        assertEquals(60, json.decodeFromString<CapacidadeResolvida>("""{$base,"minutosForaDasJanelas":60}""")
            .minutosForaDasJanelas)
        assertEquals(0, json.decodeFromString<CapacidadeResolvida>("{$base}").minutosForaDasJanelas)
    }

    @Test
    fun tipoErradoEmForaDaJanelaFalha() {
        assertFailsWith<SerializationException> { bloco(""","foraDaJanela":"talvez"""") }
    }

    @Test
    fun blocoSemCampoObrigatorioFalha() {
        assertFailsWith<SerializationException> {
            json.decodeFromString<BlocoPlano>("""{"id":"b1","ordem":1,"origem":"TAREFA","horaInicio":"19:00"}""")
        }
    }

    @Test
    fun origemInvalidaFalha() {
        assertFailsWith<SerializationException> {
            json.decodeFromString<BlocoPlano>("""{"id":"b1","duracaoMinutos":1,"ordem":1,"origem":"X"}""")
        }
    }
}
