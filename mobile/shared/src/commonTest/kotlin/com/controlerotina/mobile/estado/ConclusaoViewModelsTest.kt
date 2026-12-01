package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.BlocoExecucao
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.ItemExecucao
import com.controlerotina.mobile.api.StatusExecucao
import com.controlerotina.mobile.api.StatusPlano
import com.controlerotina.mobile.api.TarefaResumo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Animação de conclusão (change animacao-conclusao, tarefas 3.2 e 3.3): hábito, tarefa e bloco do plano. */
class ConclusaoViewModelsTest {
    private val api = FakeRotinaApi()
    private val sessao = sessaoStore(api)

    private val ler = HabitoDoDia(id = "h1", titulo = "Ler", duracaoMinutos = 15, streakAtual = 3)

    private fun habitos(scope: CoroutineScope) = HabitosViewModel(api, sessao, { HOJE }, scope)
    private fun tarefas(scope: CoroutineScope) = TarefasViewModel(api, sessao, { HOJE }, scope)
    private fun hoje(scope: CoroutineScope) = HojeViewModel(api, sessao, { HOJE }, scope)

    private fun carregamentos(prefixo: String) = api.chamadas.count { it.startsWith(prefixo) }

    private suspend fun hojeComBlocoEmAndamento(vm: HojeViewModel): BlocoNaTela {
        api.planoAtual = plano(StatusPlano.APROVADO, bloco("b1", 1))
        api.itensExecucao = listOf(
            ItemExecucao(BlocoExecucao("b1", 30, 1), TarefaResumo("t", "T"), null, execucao("e1", StatusExecucao.EM_ANDAMENTO)),
        )
        vm.carregar()
        return (vm.estado.value as EstadoHoje.Conteudo).blocos.single()
    }

    // ---- Hábitos ----

    @Test
    fun deveColocarIdEmConcluindoSemRecarregarAteAAnimacaoTerminar() = runTest {
        api.habitos = listOf(ler)
        api.xpConclusao = 10
        val vm = habitos(backgroundScope)
        vm.carregar()
        vm.concluir(ler)
        assertEquals(setOf("h1"), vm.conclusoes.estado.value.ids)
        assertEquals(mapOf("h1" to 10), vm.conclusoes.estado.value.ganhos)
        assertEquals(false, vm.estado.value.habitos.single().cumprido)
        assertEquals(1, carregamentos("habitos:"))
        vm.finalizarConclusao("h1")
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertTrue(vm.estado.value.habitos.single().cumprido)
        assertEquals(2, carregamentos("habitos:"))
    }

    @Test
    fun naoDeveEnviarDeNovoNemEmitirSegundoSinalParaHabitoConcluindo() = runTest {
        api.habitos = listOf(ler)
        val vm = habitos(backgroundScope)
        vm.carregar()
        vm.concluir(ler)
        vm.concluir(ler)
        assertEquals(1, api.chamadas.count { it.startsWith("concluirHabito") })
        assertEquals(1, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveRecarregarNemMudarEstadoAoFinalizarIdDesconhecido() = runTest {
        api.habitos = listOf(ler)
        val vm = habitos(backgroundScope)
        vm.carregar()
        vm.finalizarConclusao("fantasma")
        assertEquals(1, carregamentos("habitos:"))
        assertEquals(0, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveEmitirSinalNemFicarConcluindoQuandoHabitoRetorna409() = runTest {
        api.habitos = listOf(ler)
        api.falhaEm = mapOf("concluirHabito" to erroHttp(409, "Hábito não elegível"))
        val vm = habitos(backgroundScope)
        vm.carregar()
        vm.concluir(ler)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
        assertEquals(false, vm.estado.value.habitos.single().cumprido)
        assertEquals(null, vm.estado.value.ocupado)
    }

    @Test
    fun naoDeveEmitirSinalQuandoHabitoRetorna500() = runTest {
        api.habitos = listOf(ler)
        api.falhaEm = mapOf("concluirHabito" to erroHttp(500, "Erro interno"))
        val vm = habitos(backgroundScope)
        vm.carregar()
        vm.concluir(ler)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveDeixarIdPresoQuandoHabitoFalhaPorRede() = runTest {
        api.habitos = listOf(ler)
        api.falhaEm = mapOf("concluirHabito" to ApiErro.Rede(RuntimeException("sem rede")))
        val vm = habitos(backgroundScope)
        vm.carregar()
        vm.concluir(ler)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
        assertEquals(null, vm.estado.value.ocupado)
    }

    @Test
    fun deveLimparConclusoesAoLimparOEstadoDoHabito() = runTest {
        api.habitos = listOf(ler)
        val vm = habitos(backgroundScope)
        vm.carregar()
        vm.concluir(ler)
        vm.limpar()
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
    }

    // ---- Tarefas ----

    @Test
    fun deveColocarTarefaEmConcluindoEAdiarOCardAteOFimDaAnimacao() = runTest {
        api.xpConclusao = 25
        val t = tarefa("1", restante = 20)
        val vm = tarefas(backgroundScope)
        val versao = sessao.versao.value
        vm.executarSessao(t, AcaoSessaoTarefa.CONCLUIR, 20)
        assertEquals(setOf("1"), vm.conclusoes.estado.value.ids)
        assertEquals(mapOf("1" to 25), vm.conclusoes.estado.value.ganhos)
        assertEquals(versao, sessao.versao.value)
        assertEquals(0, carregamentos("tarefa:"))
        assertEquals(null, vm.estado.value.ocupado)
        vm.finalizarConclusao("1")
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(versao + 1, sessao.versao.value)
        assertEquals(1, carregamentos("tarefa:"))
    }

    @Test
    fun naoDeveEnviarDeNovoQuandoTarefaJaEstaConcluindo() = runTest {
        val t = tarefa("1", restante = 20)
        val vm = tarefas(backgroundScope)
        vm.executarSessao(t, AcaoSessaoTarefa.CONCLUIR, 20)
        vm.executarSessao(t, AcaoSessaoTarefa.CONCLUIR, 20)
        assertEquals(1, api.chamadas.count { it.startsWith("concluirTarefa") })
        assertEquals(1, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveConcluirTarefaBloqueada() = runTest {
        val vm = tarefas(backgroundScope)
        vm.executarSessao(tarefa("1", bloqueada = true), AcaoSessaoTarefa.CONCLUIR, 20)
        assertTrue(api.chamadas.none { it.startsWith("concluirTarefa") })
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveQuebrarQuandoAListaFicaVaziaDepoisDeConcluirOUltimoItem() = runTest {
        val vm = tarefas(backgroundScope)
        vm.executarSessao(tarefa("1", restante = 20), AcaoSessaoTarefa.CONCLUIR, 20)
        vm.finalizarConclusao("1")
        assertTrue(vm.estado.value.tarefas.isEmpty())
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(null, vm.estado.value.erro)
    }

    @Test
    fun naoDeveEmitirSinalQuandoTarefaRetorna409() = runTest {
        api.falhaEm = mapOf("concluirTarefa" to erroHttp(409, "Tarefa bloqueada"))
        val vm = tarefas(backgroundScope)
        vm.executarSessao(tarefa("1", restante = 20), AcaoSessaoTarefa.CONCLUIR, 20)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
        assertEquals(1, carregamentos("tarefa:"))
    }

    @Test
    fun naoDeveEmitirSinalQuandoTarefaRetorna500() = runTest {
        api.falhaEm = mapOf("concluirTarefa" to erroHttp(500, "Erro interno"))
        val vm = tarefas(backgroundScope)
        vm.executarSessao(tarefa("1", restante = 20), AcaoSessaoTarefa.CONCLUIR, 20)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
        assertEquals(null, vm.estado.value.ocupado)
    }

    @Test
    fun naoDeveDeixarTarefaPresaQuandoRedeFalha() = runTest {
        api.falhaEm = mapOf("concluirTarefa" to ApiErro.Rede(RuntimeException("sem rede")))
        val vm = tarefas(backgroundScope)
        vm.executarSessao(tarefa("1", restante = 20), AcaoSessaoTarefa.CONCLUIR, 20)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveEmitirSinalAoIniciarSessaoDeTarefa() = runTest {
        val vm = tarefas(backgroundScope)
        vm.executarSessao(tarefa("1", restante = 20), AcaoSessaoTarefa.INICIAR, 20)
        assertEquals(0, vm.conclusoes.estado.value.sinais)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
    }

    // ---- Hoje (blocos do plano) ----

    @Test
    fun deveColocarBlocoEmConcluindoERecarregarSoNoFim() = runTest {
        api.xpConclusao = 12
        val vm = hoje(backgroundScope)
        val item = hojeComBlocoEmAndamento(vm)
        vm.concluir(item)
        assertEquals(setOf("b1"), vm.conclusoes.estado.value.ids)
        assertEquals(mapOf("b1" to 12), vm.conclusoes.estado.value.ganhos)
        assertEquals(1, carregamentos("plano:"))
        vm.finalizarConclusao("b1")
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(2, carregamentos("plano:"))
    }

    @Test
    fun naoDeveEnviarDeNovoQuandoBlocoJaEstaConcluindo() = runTest {
        val vm = hoje(backgroundScope)
        val item = hojeComBlocoEmAndamento(vm)
        vm.concluir(item)
        vm.concluir(item)
        assertEquals(1, api.chamadas.count { it.startsWith("concluir:") })
        assertEquals(1, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveConcluirBlocoQueNaoEstaEmAndamento() = runTest {
        api.planoAtual = plano(StatusPlano.APROVADO, bloco("b1", 1))
        val vm = hoje(backgroundScope)
        vm.carregar()
        val item = (vm.estado.value as EstadoHoje.Conteudo).blocos.single()
        vm.concluir(item)
        assertTrue(api.chamadas.none { it.startsWith("concluir:") })
        assertEquals(0, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveEmitirSinalQuandoBlocoRetorna409() = runTest {
        val vm = hoje(backgroundScope)
        val item = hojeComBlocoEmAndamento(vm)
        api.falhaEm = mapOf("concluir" to erroHttp(409, "Execução já concluída"))
        vm.concluir(item)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
        assertIs<EstadoHoje.Conteudo>(vm.estado.value)
        assertEquals(null, vm.ocupado.value)
    }

    @Test
    fun naoDeveEmitirSinalQuandoBlocoRetorna500() = runTest {
        val vm = hoje(backgroundScope)
        val item = hojeComBlocoEmAndamento(vm)
        api.falhaEm = mapOf("concluir" to erroHttp(500, "Erro interno"))
        vm.concluir(item)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
    }

    @Test
    fun naoDeveDeixarBlocoPresoQuandoRedeFalha() = runTest {
        val vm = hoje(backgroundScope)
        val item = hojeComBlocoEmAndamento(vm)
        api.falhaEm = mapOf("concluir" to ApiErro.Rede(RuntimeException("sem rede")))
        vm.concluir(item)
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty())
        assertEquals(0, vm.conclusoes.estado.value.sinais)
        assertEquals(null, vm.ocupado.value)
    }
}
