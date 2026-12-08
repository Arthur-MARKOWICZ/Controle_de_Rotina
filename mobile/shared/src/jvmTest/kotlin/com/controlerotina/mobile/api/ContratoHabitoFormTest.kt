package com.controlerotina.mobile.api

import com.controlerotina.mobile.dominio.ValidacaoHabito
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Modelos do formulário de hábito e limites de [ValidacaoHabito] conferidos com `contract/openapi.json` (design D5). */
class ContratoHabitoFormTest {
    private val caminho = System.getProperty("contrato.arquivo")
    private val contrato by lazy { VerificadorContrato.doArquivo(caminho) }
    private val schemas by lazy {
        Json.parseToJsonElement(File(caminho).readText()).jsonObject["components"]!!.jsonObject["schemas"]!!.jsonObject
    }

    private fun maxLength(schema: String, campo: String) =
        schemas[schema]!!.jsonObject["properties"]!!.jsonObject[campo]!!.jsonObject["maxLength"]!!.jsonPrimitive.int

    @Test
    fun modelosDeHabitoDevemSerCompativeisComOContrato() {
        val problemas = contrato.verificarModelo(Habito.serializer().descriptor, "HabitoResponse", resposta = true) +
            contrato.verificarModelo(TagResumo.serializer().descriptor, "TagResumoResponse", resposta = true) +
            contrato.verificarModelo(ObjetivoResumo.serializer().descriptor, "ObjetivoResumoResponse", resposta = true) +
            contrato.verificarModelo(Tag.serializer().descriptor, "TagResponse", resposta = true) +
            contrato.verificarModelo(Objetivo.serializer().descriptor, "ObjetivoResponse", resposta = true) +
            contrato.verificarModelo(CriarHabitoRequest.serializer().descriptor, "CriarHabitoRequest", resposta = false) +
            contrato.verificarEnum(StatusHabito.serializer().descriptor, "HabitoResponse", "status") +
            contrato.verificarEnum(StatusObjetivo.serializer().descriptor, "ObjetivoResponse", "status") +
            contrato.verificarEnum(TipoHabito.serializer().descriptor, "HabitoResponse", "tipo")
        assertEquals(emptyList(), problemas, problemas.joinToString("\n"))
    }

    @Test
    fun limitesDeTamanhoDevemSerOsDoContrato() {
        assertEquals(ValidacaoHabito.TITULO_MAX, maxLength("CriarHabitoRequest", "titulo"))
        assertEquals(ValidacaoHabito.TITULO_MAX, maxLength("AtualizarHabitoRequest", "titulo"))
        assertEquals(ValidacaoHabito.DESCRICAO_MAX, maxLength("CriarHabitoRequest", "descricao"))
        assertEquals(ValidacaoHabito.UNIDADE_MAX, maxLength("CriarHabitoRequest", "unidade"))
    }

    @Test
    fun contratoExigeAoMenosUmDiaComoAValidacao() {
        val dias = schemas["CriarHabitoRequest"]!!.jsonObject["properties"]!!.jsonObject["diasSemana"]!!.jsonObject
        assertEquals(1, dias["minItems"]!!.jsonPrimitive.int)
    }
}
