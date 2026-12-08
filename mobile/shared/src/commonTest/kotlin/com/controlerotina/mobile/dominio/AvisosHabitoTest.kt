package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.lembrete.BRT
import com.controlerotina.mobile.lembrete.MotivoPulo
import com.controlerotina.mobile.lembrete.destinoDoExtra
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class AvisosHabitoTest {
    private val dia = LocalDate(2026, 11, 13)

    // 13/11/2026 07:00 BRT = 10:00Z
    private fun h(horario: String?, vararg antes: Int, id: String = "h1", titulo: String = "Ler", cumprido: Boolean = false) =
        HabitoDoDia(id = id, titulo = titulo, horarioPreferencial = horario, lembretesMinutosAntes = antes.toList(), cumprido = cumprido)

    private fun i(texto: String) = Instant.parse(texto)

    // ---- instantesDosAvisos ----

    @Test
    fun deveGerarOsDoisInstantesParaHabitoAsSeteComZeroEDez() {
        assertEquals(
            listOf(i("2026-11-13T09:50:00Z"), i("2026-11-13T10:00:00Z")),
            instantesDosAvisos(h("07:00", 10, 0), dia, BRT),
        )
    }

    @Test
    fun deveIgnorarAntecedenciaForaDeZeroCincoDez() {
        assertEquals(listOf(i("2026-11-13T09:50:00Z")), instantesDosAvisos(h("07:00", 10, 15, -5, 60), dia, BRT))
    }

    @Test
    fun deveDevolverListaVaziaSemLembretesSemHorarioOuHorarioInvalido() {
        assertTrue(instantesDosAvisos(h("07:00"), dia, BRT).isEmpty())
        assertTrue(instantesDosAvisos(h(null, 0), dia, BRT).isEmpty())
        assertTrue(instantesDosAvisos(h("7h", 0), dia, BRT).isEmpty())
    }

    @Test
    fun deveAceitarHorarioComSegundosEnviadoPelaApi() {
        assertEquals(listOf(i("2026-11-13T10:00:00Z")), instantesDosAvisos(h("07:00:00", 0), dia, BRT))
    }

    @Test
    fun deveNaoDuplicarAntecedenciaRepetida() {
        assertEquals(1, instantesDosAvisos(h("07:00", 10, 10), dia, BRT).size)
    }

    @Test
    fun deveCairNaVesperaQuandoHabitoAsZeroZeroCincoComDezMinutosDeAntecedencia() {
        // 00:05 do dia 13 - 10 min = 23:55 do dia 12 (BRT) = 02:55Z do dia 13
        assertEquals(listOf(i("2026-11-13T02:55:00Z")), instantesDosAvisos(h("00:05", 10), dia, BRT))
    }

    // ---- selecionarAvisosParaAgendar ----

    private fun selecionar(hoje: List<HabitoDoDia>, amanha: List<HabitoDoDia>, agora: String, fuso: TimeZone = BRT) =
        selecionarAvisosParaAgendar(hoje, amanha, i(agora), fuso).map { it.chave to it.alvoInstante }

    @Test
    fun deveAgendarAvisoDeAmanhaAsZeroZeroNaHora() {
        // 12/11 23:59 BRT; hábito de amanhã (13/11) às 00:00
        val r = selecionar(emptyList(), listOf(h("00:00", 0)), "2026-11-13T02:59:00Z")
        assertEquals(listOf("h1|2026-11-13|0" to i("2026-11-13T03:00:00Z")), r)
    }

    @Test
    fun deveAgendarSoOAvisoDeVesperaDeHabitoDeAmanhaAsZeroZeroCinco() {
        val r = selecionar(emptyList(), listOf(h("00:05", 10)), "2026-11-13T00:00:00Z") // 12/11 21:00 BRT
        assertEquals(listOf("h1|2026-11-13|10" to i("2026-11-13T02:55:00Z")), r)
    }

    @Test
    fun naoDeveAgendarHabitoDeAmanhaAsSeteHorasNemOsDeHoje() {
        assertTrue(selecionar(emptyList(), listOf(h("07:00", 0, 10)), "2026-11-13T03:05:00Z").isEmpty())
    }

    @Test
    fun deveAgendarSoAsSeteQuandoAppAbreAs0655() {
        // 06:55 BRT = 09:55Z
        val r = selecionar(listOf(h("07:00", 10, 0)), emptyList(), "2026-11-13T09:55:00Z")
        assertEquals(listOf("h1|2026-11-13|0" to i("2026-11-13T10:00:00Z")), r)
    }

    @Test
    fun deveDevolverVazioQuandoTudoJaPassou() {
        assertTrue(selecionar(listOf(h("07:00", 10, 0)), emptyList(), "2026-11-13T11:00:00Z").isEmpty())
        assertTrue(selecionar(emptyList(), emptyList(), "2026-11-13T11:00:00Z").isEmpty())
    }

    @Test
    fun deveUsarODiaDeHojeAposAVirada23h59BRT() {
        // 23:59 de 13/11 BRT = 02:59Z de 14/11: "hoje" é 13/11 e "amanhã" é 14/11
        val r = selecionar(listOf(h("23:59", 0)), listOf(h("00:00", 0, id = "h2")), "2026-11-14T02:58:00Z")
        assertEquals(listOf("h1|2026-11-13|0", "h2|2026-11-14|0"), r.map { it.first })
    }

    @Test
    fun deveRecalcularNoFusoNovoQuandoOAparelhoMudaDeFuso() {
        val manaus = TimeZone.of("America/Manaus") // UTC-4
        val agora = "2026-11-13T09:00:00Z"
        assertEquals(i("2026-11-13T10:00:00Z"), selecionar(listOf(h("07:00", 0)), emptyList(), agora, BRT).single().second)
        assertEquals(i("2026-11-13T11:00:00Z"), selecionar(listOf(h("07:00", 0)), emptyList(), agora, manaus).single().second)
    }

    // ---- decidirAviso ----

    private fun entrada(antes: Int = 0, cumprido: Boolean = false, exibido: Boolean = false): EntradaAgenda =
        avisosDoHabito(h("07:00", antes, cumprido = cumprido), dia, BRT).single().copy(exibido = exibido)

    private fun decidir(
        e: EntradaAgenda?,
        agora: String,
        api: EstadoApiHabito = EstadoApiHabito.PENDENTE,
        permitido: Boolean = true,
    ) = decidirAviso(e, i(agora), api, permitido)

    @Test
    fun deveNotificarQuandoPendenteDentroDaJanela() {
        assertNull(decidir(entrada(), "2026-11-13T10:00:00Z"))
    }

    @Test
    fun deveSilenciarQuandoCumpridoOuAusenteNaApi() {
        assertEquals(MotivoPulo.NADA_A_AVISAR, decidir(entrada(), "2026-11-13T10:00:00Z", EstadoApiHabito.CUMPRIDO))
        assertEquals(MotivoPulo.NADA_A_AVISAR, decidir(entrada(), "2026-11-13T10:00:00Z", EstadoApiHabito.AUSENTE))
    }

    @Test
    fun deveDescartarAvisoDas0650ExecutadoAs0705() {
        assertEquals(MotivoPulo.FORA_DA_JANELA, decidir(entrada(10), "2026-11-13T10:05:00Z"))
    }

    @Test
    fun deveAceitarExecucaoAdiantadaCincoMinutosEAtrasadaOitoMinutos() {
        assertNull(decidir(entrada(), "2026-11-13T09:55:00Z"))
        assertNull(decidir(entrada(), "2026-11-13T10:08:00Z"))
        assertEquals(MotivoPulo.FORA_DA_JANELA, decidir(entrada(), "2026-11-13T09:54:59Z"))
        assertEquals(MotivoPulo.FORA_DA_JANELA, decidir(entrada(), "2026-11-13T10:10:01Z"))
    }

    @Test
    fun naoDeveRepetirAvisoJaExibido() {
        assertEquals(MotivoPulo.JA_DISPAROU, decidir(entrada(exibido = true), "2026-11-13T10:00:00Z"))
    }

    @Test
    fun deveUsarOCacheQuandoAApiFalha() {
        assertNull(decidir(entrada(cumprido = false), "2026-11-13T10:00:00Z", EstadoApiHabito.FALHA))
        assertEquals(MotivoPulo.NADA_A_AVISAR, decidir(entrada(cumprido = true), "2026-11-13T10:00:00Z", EstadoApiHabito.FALHA))
    }

    @Test
    fun deveSilenciarSemEntradaNaAgenda() {
        assertEquals(MotivoPulo.NADA_A_AVISAR, decidir(null, "2026-11-13T10:00:00Z", EstadoApiHabito.FALHA))
    }

    @Test
    fun deveSilenciarComSessaoExpiradaESemPermissao() {
        assertEquals(MotivoPulo.SEM_SESSAO, decidir(entrada(), "2026-11-13T10:00:00Z", EstadoApiHabito.SESSAO_EXPIRADA))
        assertEquals(MotivoPulo.SEM_PERMISSAO, decidir(entrada(), "2026-11-13T10:00:00Z", permitido = false))
    }

    // ---- texto, ids e destino ----

    @Test
    fun deveMontarTextoDeDezMinutosENaHora() {
        val dez = montarAvisoHabito(entrada(10))
        assertEquals("Ler — começa em 10 min", dez.texto)
        assertEquals("Ler — agora", montarAvisoHabito(entrada(0)).texto)
        assertEquals(DestinoLembrete.HABITOS, dez.destino)
        assertNull(dez.tipo)
    }

    @Test
    fun deveUsarTituloPadraoQuandoHabitoSemTitulo() {
        val e = avisosDoHabito(h("07:00", 0, titulo = " "), dia, BRT).single()
        assertEquals("Hábito — agora", montarAvisoHabito(e).texto)
    }

    @Test
    fun deveGerarIdEstavelEDistintoPorHabitoAntecedenciaEDia() {
        val a = idNotificacaoAviso("h1|2026-11-13|0")
        assertEquals(a, idNotificacaoAviso("h1|2026-11-13|0"))
        val outros = listOf("h1|2026-11-13|10", "h2|2026-11-13|0", "h1|2026-11-14|0").map(::idNotificacaoAviso)
        assertTrue(outros.none { it == a } && outros.toSet().size == 3)
        assertTrue((outros + a).all { ehIdAvisoHabito(it) && !ehIdNotificacaoHabitos(it) })
    }

    @Test
    fun deveManterOsIdsDosLembretesAntigos() {
        assertEquals(1001, TipoLembrete.RESUMO.idNotificacao())
        assertEquals(1002, TipoLembrete.PRAZO.idNotificacao())
        assertNotEquals(1001, montarAvisoHabito(entrada()).id)
    }

    @Test
    fun deveIgnorarExtraDeDestinoDesconhecido() {
        assertNull(destinoDoExtra("OUTRA_COISA"))
        assertNull(destinoDoExtra(null))
        assertEquals(DestinoLembrete.HABITOS, destinoDoExtra("HABITOS"))
    }

    // ---- agendamento diário ----

    @Test
    fun deveCalcularOProximoZeroZeroCincoNaViradaDeDia() {
        // 23:59 BRT de 13/11 -> 00:05 BRT de 14/11 = 03:05Z
        assertEquals(i("2026-11-14T03:05:00Z"), proximoAgendamentoDiario(i("2026-11-14T02:59:00Z"), BRT))
        // 00:04 BRT ainda é hoje; 00:05 exato vai para amanhã (estritamente depois)
        assertEquals(i("2026-11-14T03:05:00Z"), proximoAgendamentoDiario(i("2026-11-14T03:04:00Z"), BRT))
        assertEquals(i("2026-11-15T03:05:00Z"), proximoAgendamentoDiario(i("2026-11-14T03:05:00Z"), BRT))
    }

    @Test
    fun deveRecalcularOProximoDiarioNoFusoNovo() {
        val manaus = TimeZone.of("America/Manaus")
        assertEquals(i("2026-11-14T04:05:00Z"), proximoAgendamentoDiario(i("2026-11-14T02:59:00Z"), manaus))
    }
}
