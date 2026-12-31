package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.DiaSemana
import com.controlerotina.mobile.api.Habito
import com.controlerotina.mobile.api.TipoHabito
import com.controlerotina.mobile.dominio.CampoHabito
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HabitoFormViewModelTest {
    private val api = FakeRotinaApi()
    private val salvos = mutableListOf<Habito?>()
    private val vm = HabitoFormViewModel(api, sessaoStore(api)) { salvos += it }

    private fun erros() = vm.estado.value.erros

    @Test
    fun criarAbreVazioComTipoTempoTrintaMinutosENenhumDia() = runTest {
        vm.abrir(null)
        val e = vm.estado.value
        assertEquals(TipoHabito.TEMPO, e.valores.tipo)
        assertEquals("30", e.valores.duracao)
        assertTrue(e.valores.dias.isEmpty())
        assertTrue(e.tipoEditavel)
        assertFalse(e.alterado)
    }

    @Test
    fun salvarComVariosErrosMarcaTodosFocaOPrimeiroENaoEnvia() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(duracao = "20") }
        assertFalse(vm.salvar())
        assertEquals(setOf(CampoHabito.TITULO, CampoHabito.DURACAO, CampoHabito.DIAS), erros().keys)
        assertEquals(CampoHabito.TITULO, vm.estado.value.foco?.campo)
        assertEquals(3, vm.estado.value.pendencias)
        assertTrue(api.habitosCriados.isEmpty())
        assertNull(vm.estado.value.erroServidor)
    }

    @Test
    fun corrigirUmCampoLimpaSoOErroDele() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(duracao = "20") }
        vm.salvar()
        vm.alterar { it.copy(titulo = "Alongar") }
        assertEquals(setOf(CampoHabito.DURACAO, CampoHabito.DIAS), erros().keys)
        assertEquals(2, vm.estado.value.pendencias)
    }

    @Test
    fun trocarTipoPorQuantidadeValidaUnidadeEMetaENaoADuracao() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "Ler", tipo = TipoHabito.METRICA, duracao = "20") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        assertFalse(vm.salvar())
        assertEquals(setOf(CampoHabito.UNIDADE, CampoHabito.META), erros().keys)
    }

    @Test
    fun trocarDeTipoLimpaOsErrosDosCamposDoTipoAnterior() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(duracao = "20") }
        vm.salvar()
        vm.alterar { it.copy(tipo = TipoHabito.METRICA) }
        assertFalse(CampoHabito.DURACAO in erros())
    }

    @Test
    fun chipPercorreOsErrosEmCicloAPartirDoPrimeiro() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(duracao = "20") }
        vm.salvar()
        assertEquals(CampoHabito.TITULO, vm.estado.value.foco?.campo)
        vm.irParaProximoErro()
        assertEquals(CampoHabito.DURACAO, vm.estado.value.foco?.campo)
        vm.irParaProximoErro()
        assertEquals(CampoHabito.DIAS, vm.estado.value.foco?.campo)
        vm.irParaProximoErro()
        assertEquals(CampoHabito.TITULO, vm.estado.value.foco?.campo)
    }

    @Test
    fun chipPedeFocoNovoACadaToqueMesmoComUmErroSo() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A", duracao = "20") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        vm.salvar()
        val antes = vm.estado.value.foco
        vm.irParaProximoErro()
        assertEquals(CampoHabito.DURACAO, vm.estado.value.foco?.campo)
        assertTrue(vm.estado.value.foco!!.seq > antes!!.seq)
    }

    @Test
    fun chipSomeQuandoOUltimoErroEhCorrigido() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.salvar()
        assertEquals(1, vm.estado.value.pendencias)
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        assertEquals(0, vm.estado.value.pendencias)
        vm.irParaProximoErro()
        assertEquals(0, vm.estado.value.pendencias)
    }

    @Test
    fun semErrosOChipNaoMudaOFoco() = runTest {
        vm.abrir(null)
        vm.irParaProximoErro()
        assertNull(vm.estado.value.foco)
    }

    @Test
    fun criarValidoEnviaOPedidoEAvisaQuemOuve() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "  Alongar ", descricao = " ") }
        vm.definirDias(setOf(DiaSemana.QUARTA, DiaSemana.SEGUNDA))
        assertTrue(vm.salvar())
        val pedido = api.habitosCriados.single()
        assertEquals("Alongar", pedido.titulo)
        assertEquals(listOf(DiaSemana.SEGUNDA, DiaSemana.QUARTA), pedido.diasSemana)
        assertNull(pedido.descricao)
        assertEquals(30, pedido.duracaoMinutos)
        assertEquals(1, salvos.size)
        assertFalse(vm.estado.value.enviando)
    }

    @Test
    fun criarMetricaEnviaUnidadeEMetaSemDuracao() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "Ler", tipo = TipoHabito.METRICA, unidade = "páginas", meta = "10") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        assertTrue(vm.salvar())
        val p = api.habitosCriados.single()
        assertEquals("páginas", p.unidade)
        assertEquals(10, p.metaDiaria)
        assertNull(p.duracaoMinutos)
    }

    @Test
    fun editarCarregaOHabitoETipoNaoEhEditavel() = runTest {
        api.habitoPorId = { habitoForm(it).copy(titulo = "Ler", descricao = "x", horarioPreferencial = "07:00:00", lembretesMinutosAntes = listOf(0)) }
        vm.abrir("h1")
        val e = vm.estado.value
        assertEquals("Ler", e.valores.titulo)
        assertEquals("07:00", e.valores.horario)
        assertEquals(setOf(0), e.valores.lembretes)
        assertFalse(e.tipoEditavel)
        assertFalse(e.alterado)
    }

    @Test
    fun editarSalvaComPatchCompletoELimpaHorarioComNuloExplicito() = runTest {
        api.habitoPorId = { habitoForm(it).copy(horarioPreferencial = "07:00:00", lembretesMinutosAntes = listOf(0, 10)) }
        vm.abrir("h1")
        vm.alterar { it.copy(horario = "") }
        assertTrue(vm.estado.value.avisoLembretes)
        assertTrue(vm.salvar())
        val (id, corpo) = api.habitosAtualizados.single()
        assertEquals("h1", id)
        assertEquals(JsonNull, corpo["horarioPreferencial"])
        assertEquals(JsonArray(emptyList()), corpo["lembretesMinutosAntes"])
        assertEquals(JsonPrimitive(30), corpo["duracaoMinutos"])
        assertEquals(JsonPrimitive(""), corpo["descricao"])
        assertTrue(api.habitosCriados.isEmpty())
    }

    @Test
    fun limparHorarioRemoveLembretesEAvisaEDefinirHorarioDeNovoApagaOAviso() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(horario = "07:00", lembretes = setOf(0, 5)) }
        assertFalse(vm.estado.value.avisoLembretes)
        vm.alterar { it.copy(horario = "") }
        assertTrue(vm.estado.value.valores.lembretes.isEmpty())
        assertTrue(vm.estado.value.avisoLembretes)
        vm.alterar { it.copy(horario = "08:00") }
        assertFalse(vm.estado.value.avisoLembretes)
    }

    @Test
    fun semHorarioOsLembretesNaoSaemNoPedido() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        assertTrue(vm.salvar())
        assertEquals(emptyList(), api.habitosCriados.single().lembretesMinutosAntes)
    }

    @Test
    fun erro409EmTelaDeServidorNaoMarcaCampoMantemDadosENaoContaNoChip() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "Alongar") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        api.falhaEm = mapOf("criarHabito" to erroHttp(409, "Hábito já existe"))
        assertFalse(vm.salvar())
        val e = vm.estado.value
        assertEquals("Hábito já existe", e.erroServidor)
        assertTrue(e.erros.isEmpty())
        assertEquals(0, e.pendencias)
        assertEquals("Alongar", e.valores.titulo)
        assertFalse(e.enviando)
        assertTrue(salvos.isEmpty())
    }

    @Test
    fun tirarAMetaDeUmHabitoFonteMostraAMensagemDaApiEMantemOFormulario() = runTest {
        api.habitoPorId = { habitoForm(it).copy(titulo = "Correr") }
        vm.abrir("h1")
        vm.alterar { it.copy(titulo = "Trotar") }
        api.falhaEm = mapOf("patchHabito" to erroHttp(409, "Hábito é a fonte do alvo"))
        assertFalse(vm.salvar())
        val e = vm.estado.value
        assertEquals("Hábito é a fonte do alvo", e.erroServidor)
        assertTrue(e.erros.isEmpty())
        assertEquals("Trotar", e.valores.titulo)
        assertTrue(e.alterado)
        assertFalse(e.enviando)
        assertTrue(salvos.isEmpty())
    }

    @Test
    fun erro500MostraMensagemDoServidorSemMarcarCampo() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        api.falhaEm = mapOf("criarHabito" to erroHttp(500, "Falha interna"))
        assertFalse(vm.salvar())
        assertEquals("Falha interna", vm.estado.value.erroServidor)
        assertTrue(vm.estado.value.erros.isEmpty())
    }

    @Test
    fun semRedeMostraMensagemDeConexaoEMantemOTexto() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "Alongar") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        api.falhaEm = mapOf("criarHabito" to ApiErro.Rede(RuntimeException("x")))
        assertFalse(vm.salvar())
        assertEquals(MSG_SEM_CONEXAO, vm.estado.value.erroServidor)
        assertEquals("Alongar", vm.estado.value.valores.titulo)
        assertTrue(vm.estado.value.erros.isEmpty())
    }

    @Test
    fun novoSalvarAposFalhaDeServidorTentaDeNovoELimpaAMensagem() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        api.falhaEm = mapOf("criarHabito" to erroHttp(500))
        vm.salvar()
        api.falhaEm = emptyMap()
        assertTrue(vm.salvar())
        assertNull(vm.estado.value.erroServidor)
        assertEquals(1, api.habitosCriados.size)
    }

    @Test
    fun duploToqueEmSalvarEnviaUmaRequisicaoSo() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        val liberar = CompletableDeferred<Unit>()
        api.gateHabito = { liberar.await() }
        val primeiro = async { vm.salvar() }
        advanceUntilIdle()
        assertTrue(vm.estado.value.enviando)
        assertFalse(vm.salvar())
        liberar.complete(Unit)
        assertTrue(primeiro.await())
        assertEquals(1, api.habitosCriados.size)
    }

    @Test
    fun erroAoCarregarHabitoFicaNoEstadoSemFormulario() = runTest {
        api.falhaEm = mapOf("habito" to erroHttp(404, "Hábito não encontrado"))
        vm.abrir("x")
        assertEquals("Hábito não encontrado", vm.estado.value.erroCarga)
        assertFalse(vm.estado.value.carregando)
    }

    @Test
    fun excluirChamaAApiEAvisaComNulo() = runTest {
        vm.abrir("h1")
        assertTrue(vm.excluir())
        assertEquals(listOf("h1"), api.habitosExcluidos)
        assertEquals(listOf<Habito?>(null), salvos)
    }

    @Test
    fun excluirFalhoMantemOFormularioComMensagem() = runTest {
        vm.abrir("h1")
        api.falhaEm = mapOf("excluirHabito" to erroHttp(404, "Hábito não encontrado"))
        assertFalse(vm.excluir())
        assertEquals("Hábito não encontrado", vm.estado.value.erroServidor)
        assertTrue(salvos.isEmpty())
    }

    @Test
    fun excluirAoCriarNaoFazNada() = runTest {
        vm.abrir(null)
        assertFalse(vm.excluir())
        assertTrue(api.habitosExcluidos.isEmpty())
    }
}
