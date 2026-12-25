package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.DiaSemana
import com.controlerotina.mobile.api.TipoHabito
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ValidacaoHabitoTest {
    private val valido = HabitoFormValores(titulo = "Alongar", dias = setOf(DiaSemana.SEGUNDA))
    private fun erros(v: HabitoFormValores) = ValidacaoHabito.validar(v).associate { it.campo to it.mensagem }

    @Test
    fun formularioValidoNaoTemErros() = assertEquals(emptyList(), ValidacaoHabito.validar(valido))

    @Test
    fun tituloVazioOuSoEspacosPedeOTitulo() {
        assertEquals("Informe o título.", erros(valido.copy(titulo = "   "))[CampoHabito.TITULO])
    }

    @Test
    fun tituloAcimaDe120CaracteresEhRecusadoEOLimiteExatoPassa() {
        assertEquals("O título deve ter no máximo 120 caracteres.", erros(valido.copy(titulo = "a".repeat(121)))[CampoHabito.TITULO])
        assertEquals(emptyList(), ValidacaoHabito.validar(valido.copy(titulo = "a".repeat(120))))
    }

    @Test
    fun descricaoAcimaDe2000EhRecusada() {
        assertEquals("A descrição deve ter no máximo 2000 caracteres.", erros(valido.copy(descricao = "a".repeat(2001)))[CampoHabito.DESCRICAO])
    }

    @Test
    fun duracaoVintePedeMultiploDeQuinze() {
        assertEquals("A duração deve ser no mínimo 15 minutos e múltiplo de 15.", erros(valido.copy(duracao = "20"))[CampoHabito.DURACAO])
        assertEquals("A duração deve ser no mínimo 15 minutos e múltiplo de 15.", erros(valido.copy(duracao = "0"))[CampoHabito.DURACAO])
        assertEquals(emptyList(), ValidacaoHabito.validar(valido.copy(duracao = "15")))
    }

    @Test
    fun duracaoVaziaPedeADuracao() {
        assertEquals("Informe a duração em minutos.", erros(valido.copy(duracao = ""))[CampoHabito.DURACAO])
    }

    @Test
    fun metricaSemUnidadeEMetaErraEsesDoisENaoValidaDuracao() {
        val e = erros(valido.copy(tipo = TipoHabito.METRICA, duracao = "20"))
        assertEquals("Informe a unidade (ex.: páginas).", e[CampoHabito.UNIDADE])
        assertEquals("Informe uma meta entre 1 e 100000.", e[CampoHabito.META])
        assertFalse(CampoHabito.DURACAO in e)
    }

    @Test
    fun metaZeroEAcimaDeCemMilSaoRecusadasEOsLimitesPassam() {
        val m = valido.copy(tipo = TipoHabito.METRICA, unidade = "páginas")
        assertTrue(CampoHabito.META in erros(m.copy(meta = "0")))
        assertTrue(CampoHabito.META in erros(m.copy(meta = "100001")))
        assertEquals(emptyList(), ValidacaoHabito.validar(m.copy(meta = "1")))
        assertEquals(emptyList(), ValidacaoHabito.validar(m.copy(meta = "100000")))
    }

    @Test
    fun unidadeAcimaDe30EhRecusada() {
        val m = valido.copy(tipo = TipoHabito.METRICA, meta = "5", unidade = "u".repeat(31))
        assertEquals("A unidade deve ter no máximo 30 caracteres.", erros(m)[CampoHabito.UNIDADE])
    }

    @Test
    fun nenhumDiaPedeAoMenosUm() {
        assertEquals(
            "Selecione pelo menos um dia da semana. Use os atalhos ou os dias.",
            erros(valido.copy(dias = emptySet()))[CampoHabito.DIAS],
        )
    }

    @Test
    fun horarioForaDeHHMMEhRecusadoEVazioEOpcional() {
        assertEquals("Informe um horário válido.", erros(valido.copy(horario = "7:3"))[CampoHabito.HORARIO])
        assertEquals("Informe um horário válido.", erros(valido.copy(horario = "25:00"))[CampoHabito.HORARIO])
        assertEquals("Informe um horário válido.", erros(valido.copy(horario = "12:60"))[CampoHabito.HORARIO])
        assertEquals(emptyList(), ValidacaoHabito.validar(valido.copy(horario = "")))
        assertEquals(emptyList(), ValidacaoHabito.validar(valido.copy(horario = "23:59")))
    }

    @Test
    fun errosVemNaOrdemDoFormulario() {
        val v = HabitoFormValores(titulo = "", descricao = "a".repeat(2001), duracao = "20", horario = "99:99")
        assertEquals(
            listOf(CampoHabito.TITULO, CampoHabito.DESCRICAO, CampoHabito.DURACAO, CampoHabito.DIAS, CampoHabito.HORARIO),
            ValidacaoHabito.validar(v).map { it.campo },
        )
    }

    @Test
    fun diasETagsEmOutraOrdemNaoAlteramOFormulario() {
        val a = valido.copy(dias = linkedSetOf(DiaSemana.SEGUNDA, DiaSemana.QUARTA), tagIds = linkedSetOf("t1", "t2"), lembretes = linkedSetOf(0, 5))
        val b = valido.copy(dias = linkedSetOf(DiaSemana.QUARTA, DiaSemana.SEGUNDA), tagIds = linkedSetOf("t2", "t1"), lembretes = linkedSetOf(5, 0))
        assertFalse(formularioAlterado(a, b))
        assertTrue(formularioAlterado(a, b.copy(tagIds = setOf("t1"))))
    }

    @Test
    fun horarioDigitadoGanhaOsDoisPontosSozinho() {
        assertEquals("07:30", formatarHorarioDigitado("0730"))
        assertEquals("07", formatarHorarioDigitado("07"))
        assertEquals("07:30", formatarHorarioDigitado("07:30xyz99"))
        assertEquals("", formatarHorarioDigitado("ab"))
    }

    @Test
    fun rotuloDiaCobreASemana() {
        assertEquals("Seg", rotuloDia(DiaSemana.SEGUNDA))
        assertEquals("Ter", rotuloDia(DiaSemana.TERCA))
        assertEquals("Qua", rotuloDia(DiaSemana.QUARTA))
        assertEquals("Qui", rotuloDia(DiaSemana.QUINTA))
        assertEquals("Sex", rotuloDia(DiaSemana.SEXTA))
        assertEquals("Sáb", rotuloDia(DiaSemana.SABADO))
        assertEquals("Dom", rotuloDia(DiaSemana.DOMINGO))
    }

    @Test
    fun rotuloAntecedenciaNaHoraOuMinutos() {
        assertEquals("Na hora", rotuloAntecedencia(0))
        assertEquals("15 min antes", rotuloAntecedencia(15))
    }
}
