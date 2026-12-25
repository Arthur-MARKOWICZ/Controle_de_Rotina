package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.AcaoTarefaLote
import com.controlerotina.mobile.api.AcoesTarefasLoteRequest
import com.controlerotina.mobile.api.AcoesTarefasLoteResponse
import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.ErroCampo
import com.controlerotina.mobile.api.ProblemDetail
import com.controlerotina.mobile.api.TarefaLoteFalhaResponse
import com.controlerotina.mobile.api.TarefaLoteItemResponse
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TarefasViewModelTest {
    private val api = FakeRotinaApi()
    private val sessao = sessaoStore(api)

    private fun vm(scope: kotlinx.coroutines.CoroutineScope) = TarefasViewModel(api, sessao, { HOJE }, scope)

    @Test
    fun paginacaoAnexaProximaPaginaEParaNoFim() = runTest {
        api.paginas = listOf(listOf(tarefa("1"), tarefa("2")), listOf(tarefa("3")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        assertEquals(listOf("1", "2"), vm.estado.value.tarefas.map { it.id })
        assertFalse(vm.estado.value.fim)

        vm.carregarMais()
        assertEquals(listOf("1", "2", "3"), vm.estado.value.tarefas.map { it.id })
        assertTrue(vm.estado.value.fim)

        vm.carregarMais()
        assertEquals(2, api.chamadas.count { it.startsWith("tarefas:") }, "não busca depois do fim")
    }

    @Test
    fun listaVaziaTerminaCarregamento() = runTest {
        val vm = vm(backgroundScope)
        vm.recarregar()
        assertTrue(vm.estado.value.tarefas.isEmpty())
        assertFalse(vm.estado.value.carregandoInicial)
    }

    @Test
    fun criarSoComTituloInsereNoTopo() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alterarTitulo("  Comprar pão  ")
        assertTrue(vm.criar())
        assertEquals("Comprar pão", api.criadas.single().titulo)
        assertNull(api.criadas.single().duracaoMinutos)
        assertNull(api.criadas.single().prazo)
        assertEquals("Comprar pão", vm.estado.value.tarefas.first().titulo)
        assertEquals("", vm.form.value.titulo)
    }

    @Test
    fun tituloVazioNaoEnvia() = runTest {
        val vm = vm(backgroundScope)
        assertFalse(vm.criar())
        assertEquals("Informe o título", vm.form.value.errosCampo["titulo"])
        assertTrue(api.criadas.isEmpty())
    }

    @Test
    fun tituloLimitadoA120() = runTest {
        val vm = vm(backgroundScope)
        vm.alterarTitulo("a".repeat(200))
        assertEquals(120, vm.form.value.titulo.length)
    }

    @Test
    fun erro400MapeiaParaOCampo() = runTest {
        api.falhaEm = mapOf(
            "criar" to ApiErro.Http(
                400,
                ProblemDetail(400, "Dados inválidos", errors = listOf(ErroCampo("duracaoMinutos", "deve ser maior que 0"))),
            ),
        )
        val vm = vm(backgroundScope)
        vm.alterarTitulo("X")
        vm.alterarDuracao("0")
        assertFalse(vm.criar())
        assertEquals("deve ser maior que 0", vm.form.value.errosCampo["duracaoMinutos"])
    }

    @Test
    fun iniciarEnviaDuracaoEAbreSessao() = runTest {
        val t = tarefa("1", restante = 80)
        api.paginas = listOf(listOf(t))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.executarSessao(t, AcaoSessaoTarefa.INICIAR, 30)
        assertTrue("iniciarTarefa:1:30" in api.chamadas)
        assertEquals("e-1", sessao.sessao.value?.execucaoId)
        assertTrue(sessao.sessao.value!!.avulsaDeTarefa)
    }

    @Test
    fun concluirComRestante() = runTest {
        val t = tarefa("1", restante = 20)
        val vm = vm(backgroundScope)
        vm.executarSessao(t, AcaoSessaoTarefa.CONCLUIR, 20)
        assertTrue("concluirTarefa:1:20" in api.chamadas)
    }

    @Test
    fun duracaoAcimaDoRestanteNaoEnvia() = runTest {
        val vm = vm(backgroundScope)
        vm.executarSessao(tarefa("1", restante = 20), AcaoSessaoTarefa.INICIAR, 30)
        assertTrue(api.chamadas.none { it.startsWith("iniciarTarefa") })
    }

    @Test
    fun recusaDaApiRecarregaOCardComoBloqueado() = runTest {
        val t = tarefa("1")
        api.paginas = listOf(listOf(t))
        api.falhaEm = mapOf("iniciarTarefa" to erroHttp(409, "Tarefa bloqueada por espera"))
        api.tarefaPorId = { tarefa(it, bloqueada = true) }
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.executarSessao(t, AcaoSessaoTarefa.INICIAR, 30)
        assertTrue(vm.estado.value.tarefas.single().bloqueada)
        assertFalse(vm.podeSessao(vm.estado.value.tarefas.single()))
        assertNull(vm.estado.value.ocupado)
    }

    @Test
    fun limparApagaListaEFormulario() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alterarTitulo("rascunho")
        vm.limpar()
        assertTrue(vm.estado.value.tarefas.isEmpty())
        assertEquals("", vm.form.value.titulo)
    }

    @Test
    fun selecaoMarcaTarefaEEnviaLotePorIds() = runTest {
        api.paginas = listOf(listOf(tarefa("1"), tarefa("2")))
        api.loteResposta = AcoesTarefasLoteResponse(
            aplicadas = listOf(TarefaLoteItemResponse("1", "T1")),
        )
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.iniciarSelecao()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR))
        assertEquals(listOf("1"), api.ultimoLote?.ids)
        assertEquals(AcaoTarefaLote.CONCLUIR, api.ultimoLote?.acao)
    }

    @Test
    fun previaExclusaoUsaContagemDoServidor() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.previaTotal = 3
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        assertEquals(3, vm.previaExclusao())
        assertEquals(listOf("1"), api.ultimaPrevia?.ids)
    }

    @Test
    fun previaExclusaoDoFiltroEnviaFiltro() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.previaTotal = 8
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.selecionarTodasDoFiltro()
        assertEquals(8, vm.previaExclusao())
        assertEquals(true, api.ultimaPrevia?.filtro?.somenteRaizes)
        assertEquals(null, api.ultimaPrevia?.ids)
    }

    @Test
    fun selecionarTodasDoFiltroEnviaFiltro() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.selecionarTodasDoFiltro()
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.ALTERAR_PRAZO, semPrazo = true))
        assertEquals(true, api.ultimoLote?.filtro?.somenteRaizes)
        assertEquals(null, api.ultimoLote?.ids)
    }

    @Test
    fun falhaParcialMantemModoSelecao() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.loteResposta = AcoesTarefasLoteResponse(
            falhas = listOf(TarefaLoteFalhaResponse("1", "T1", "Tarefa bloqueada")),
        )
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR))
        assertEquals("Tarefa bloqueada", vm.estado.value.loteResultado?.falhas?.single()?.motivo)
        assertTrue(vm.estado.value.selecionadas.isEmpty())
    }

    @Test
    fun exclusaoGuardaIdsParaDesfazer() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.loteResposta = AcoesTarefasLoteResponse(idsExcluidos = listOf("1"))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR))
        assertEquals(listOf("1"), vm.estado.value.idsDesfazer)
    }

    @Test
    fun cancelarSelecaoLimpaMarcas() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.cancelarSelecao()
        assertFalse(vm.estado.value.modoSelecao)
        assertTrue(vm.estado.value.selecionadas.isEmpty())
    }

    @Test
    fun loteOcupadoNaoDisparaSegundaChamada() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR))
        val chamadas = api.chamadas.count { it.startsWith("lote:") }
        assertEquals(1, chamadas)
    }

    @Test
    fun desfazerLoteRestauraIdsExcluidos() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.loteResposta = AcoesTarefasLoteResponse(idsExcluidos = listOf("1"))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR))
        vm.desfazerLote()
        assertEquals(AcaoTarefaLote.RESTAURAR, api.ultimoLote?.acao)
        assertEquals(listOf("1"), api.ultimoLote?.ids)
    }

    @Test
    fun alternarSelecaoDesmarcaTarefa() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.alternarSelecao("1")
        assertTrue(vm.estado.value.selecionadas.isEmpty())
    }

    @Test
    fun desmarcarAposTodasDoFiltroMantemDemaisVisiveis() = runTest {
        api.paginas = listOf(listOf(tarefa("1"), tarefa("2"), tarefa("3")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.selecionarTodasDoFiltro()
        vm.alternarSelecao("2")
        assertEquals(setOf("1", "3"), vm.estado.value.selecionadas)
        assertFalse(vm.estado.value.selecaoFiltro)
        assertTrue(vm.estado.value.modoSelecao)
    }

    @Test
    fun selecionarVisiveisMarcaListaEFilhos() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.filhosDe = mapOf("1" to listOf(tarefa("f1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.expandir("1")
        vm.selecionarVisiveis()
        assertEquals(setOf("1", "f1"), vm.estado.value.selecionadas)
    }

    @Test
    fun selecionarVisiveisNaoMarcaFilhosRecolhidos() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.filhosDe = mapOf("1" to listOf(tarefa("f1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.expandir("1")
        vm.recolher("1")
        vm.selecionarVisiveis()
        assertEquals(setOf("1"), vm.estado.value.selecionadas)
    }

    @Test
    fun dispensarResultadoLoteLimpaFalhasEDesfazer() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.loteResposta = AcoesTarefasLoteResponse(
            falhas = listOf(TarefaLoteFalhaResponse("1", "T1", "bloqueada")),
            idsExcluidos = listOf("1"),
        )
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR))
        vm.dispensarResultadoLote()
        assertEquals(null, vm.estado.value.loteResultado)
        assertTrue(vm.estado.value.idsDesfazer.isEmpty())
    }

    @Test
    fun aplicarLoteComErroDaApiNaoLimpaSelecao() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.falhaEm = mapOf("lote" to ApiErro.Http(500, ProblemDetail(title = "Erro", detail = "falhou")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR))
        assertEquals(setOf("1"), vm.estado.value.selecionadas)
        assertFalse(vm.estado.value.loteOcupado)
    }

    @Test
    fun desfazerSemIdsNaoChamaApi() = runTest {
        val vm = vm(backgroundScope)
        vm.desfazerLote()
        assertEquals(0, api.chamadas.count { it.startsWith("lote:") })
    }

    @Test
    fun desfazerIgnoraQuandoLoteOcupado() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.loteResposta = AcoesTarefasLoteResponse(idsExcluidos = listOf("1"))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR))
        api.loteEspera = kotlinx.coroutines.CompletableDeferred()
        val primeira = launch { vm.desfazerLote() }
        while (!vm.estado.value.loteOcupado) {
            yield()
        }
        vm.desfazerLote()
        api.loteEspera?.complete(Unit)
        primeira.join()
        assertEquals(2, api.chamadas.count { it.startsWith("lote:") })
    }

    @Test
    fun desfazerComErroMantemIds() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.loteResposta = AcoesTarefasLoteResponse(idsExcluidos = listOf("1"))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR))
        api.falhaEm = mapOf("lote" to ApiErro.Http(500, ProblemDetail(title = "Erro", detail = "falhou")))
        vm.desfazerLote()
        assertEquals(listOf("1"), vm.estado.value.idsDesfazer)
    }

    @Test
    fun aplicarLoteIgnoraQuandoJaOcupado() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        api.loteEspera = kotlinx.coroutines.CompletableDeferred()
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.alternarSelecao("1")
        val primeira = launch { vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR)) }
        while (!vm.estado.value.loteOcupado) {
            yield()
        }
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR))
        api.loteEspera?.complete(Unit)
        primeira.join()
        assertEquals(1, api.chamadas.count { it.startsWith("lote:") })
    }

    @Test
    fun recolherTiraPaiDosExpandidos() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.filhosDe = mapOf("1" to listOf(tarefa("f1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.expandir("1")
        vm.recolher("1")
        assertFalse("1" in vm.estado.value.expandidos)
    }

    @Test
    fun alterarPrazoDoFormulario() = runTest {
        val vm = vm(backgroundScope)
        vm.alterarPrazo("2026-12-01T23:59:00Z", "1 dez")
        assertEquals("2026-12-01T23:59:00Z", vm.form.value.prazo)
        assertEquals("1 dez", vm.form.value.prazoRotulo)
    }

    @Test
    fun carregarTagsGuardaCatalogo() = runTest {
        api.tagsDisponiveis = listOf(com.controlerotina.mobile.api.Tag("t1", "Casa", "#000"))
        val vm = vm(backgroundScope)
        vm.carregarTags()
        assertEquals("Casa", vm.estado.value.tags.single().nome)
    }

    @Test
    fun carregarTagsVazioMantemListaVazia() = runTest {
        val vm = vm(backgroundScope)
        vm.carregarTags()
        assertTrue(vm.estado.value.tags.isEmpty())
    }

    @Test
    fun carregarTagsComErroNaoApagaEstado() = runTest {
        api.falhaEm = mapOf("tags" to ApiErro.Http(500, ProblemDetail(title = "Erro", detail = "falhou")))
        val vm = vm(backgroundScope)
        vm.carregarTags()
        assertTrue(vm.estado.value.tags.isEmpty())
    }

    @Test
    fun carregarMaisComErroAvisaEMantemLista() = runTest {
        api.paginas = listOf(listOf(tarefa("1")), listOf(tarefa("2")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        api.falhaEm = mapOf("tarefas" to ApiErro.Http(500, ProblemDetail(title = "Erro", detail = "falhou")))
        vm.carregarMais()
        assertEquals(listOf("1"), vm.estado.value.tarefas.map { it.id })
        assertFalse(vm.estado.value.carregandoMais)
    }

    @Test
    fun expandirComErroTiraDosExpandidos() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.falhaEm = mapOf("filhos" to ApiErro.Http(500, ProblemDetail(title = "Erro", detail = "falhou")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.expandir("1")
        assertFalse("1" in vm.estado.value.expandidos)
    }

    @Test
    fun atualizarPaiSemFilhosAbertosSoAtualizaCard() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.tarefaPorId = { tarefa(it).copy(titulo = "Pai novo", temFilhos = true) }
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.atualizarPai("1")
        assertEquals("Pai novo", vm.estado.value.tarefas.single().titulo)
        assertTrue(vm.estado.value.filhos.isEmpty())
    }

    @Test
    fun atualizarPaiRecarregaFilhosQuandoAberto() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.filhosDe = mapOf("1" to listOf(tarefa("f1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.expandir("1")
        api.filhosDe = mapOf("1" to listOf(tarefa("f1"), tarefa("f2")))
        vm.atualizarPai("1")
        assertEquals(listOf("f1", "f2"), vm.estado.value.filhos["1"]?.map { it.id })
    }

    @Test
    fun limparFormZeraCampos() = runTest {
        val vm = vm(backgroundScope)
        vm.alterarTitulo("rascunho")
        vm.limparForm()
        assertEquals("", vm.form.value.titulo)
    }

    @Test
    fun criarComErroDeRedeMostraErroGeral() = runTest {
        api.falhaEm = mapOf("criar" to ApiErro.Rede(RuntimeException("offline")))
        val vm = vm(backgroundScope)
        vm.alterarTitulo("X")
        assertFalse(vm.criar())
        assertEquals(MSG_SEM_CONEXAO, vm.form.value.erroGeral)
    }

    @Test
    fun carregarMaisNaoBuscaDepoisDoFim() = runTest {
        api.paginas = listOf(listOf(tarefa("1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        assertTrue(vm.estado.value.fim)
        vm.carregarMais()
        assertEquals(1, api.chamadas.count { it.startsWith("tarefas:") })
    }

    @Test
    fun criar400SemCamposMostraErroGeral() = runTest {
        api.falhaEm = mapOf("criar" to ApiErro.Http(400, ProblemDetail(400, "Dados inválidos")))
        val vm = vm(backgroundScope)
        vm.alterarTitulo("X")
        assertFalse(vm.criar())
        assertEquals("Dados inválidos", vm.form.value.erroGeral)
    }

    @Test
    fun carregarMaisNaoBuscaDuranteCargaInicial() = runTest {
        val vm = vm(backgroundScope)
        vm.carregarMais()
        assertTrue(api.chamadas.none { it.startsWith("tarefas:") })
    }

    @Test
    fun executarSessaoIgnoraQuandoOcupado() = runTest {
        val t = tarefa("1")
        api.paginas = listOf(listOf(t))
        api.iniciarEspera = kotlinx.coroutines.CompletableDeferred()
        val vm = vm(backgroundScope)
        vm.recarregar()
        val primeira = launch { vm.executarSessao(t, AcaoSessaoTarefa.INICIAR, 15) }
        while (vm.estado.value.ocupado == null) {
            yield()
        }
        vm.executarSessao(t, AcaoSessaoTarefa.INICIAR, 15)
        api.iniciarEspera?.complete(Unit)
        primeira.join()
        assertEquals(1, api.chamadas.count { it.startsWith("iniciarTarefa") })
    }

    @Test
    fun atualizarPaiBuscaFilhosSeExpandidoSemCache() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.filhosDe = mapOf("1" to listOf(tarefa("f1")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.expandir("1")
        vm.recolher("1")
        // expandido saiu, mas o cache de filhos permanece
        vm.atualizarPai("1")
        assertEquals(listOf("f1"), vm.estado.value.filhos["1"]?.map { it.id })
    }

    @Test
    fun criarIgnoraSegundoEnvio() = runTest {
        api.criarEspera = kotlinx.coroutines.CompletableDeferred()
        val vm = vm(backgroundScope)
        vm.alterarTitulo("X")
        val primeira = launch { vm.criar() }
        while (!vm.form.value.enviando) {
            yield()
        }
        assertFalse(vm.criar())
        api.criarEspera?.complete(Unit)
        primeira.join()
        assertEquals(1, api.criadas.size)
    }

    @Test
    fun finalizarConclusaoRepetidaNaoFazNada() = runTest {
        val vm = vm(backgroundScope)
        vm.finalizarConclusao("1")
        assertTrue(api.chamadas.none { it.startsWith("tarefa:") })
    }

    @Test
    fun recarregarComErroMostraMensagem() = runTest {
        api.falhaEm = mapOf("tarefas" to ApiErro.Http(500, ProblemDetail(title = "Erro", detail = "falhou")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        assertEquals("falhou", vm.estado.value.erro)
        assertFalse(vm.estado.value.carregandoInicial)
    }

    @Test
    fun carregarMaisNaoBuscaEnquantoJaCarrega() = runTest {
        api.paginas = listOf(listOf(tarefa("1")), listOf(tarefa("2")))
        val vm = vm(backgroundScope)
        vm.recarregar()
        api.tarefasEspera = kotlinx.coroutines.CompletableDeferred()
        val primeira = launch { vm.carregarMais() }
        while (!vm.estado.value.carregandoMais) {
            yield()
        }
        vm.carregarMais()
        api.tarefasEspera?.complete(Unit)
        primeira.join()
        assertEquals(1, api.chamadas.count { it == "tarefas:1" })
    }

    @Test
    fun atualizarPaiBuscaFilhosQuandoExpandidoAntesDoCache() = runTest {
        api.paginas = listOf(listOf(tarefa("1").copy(temFilhos = true)))
        api.filhosDe = mapOf("1" to listOf(tarefa("f1")))
        api.filhosEspera = kotlinx.coroutines.CompletableDeferred()
        val vm = vm(backgroundScope)
        vm.recarregar()
        val expandindo = launch { vm.expandir("1") }
        while ("1" !in vm.estado.value.expandidos) {
            yield()
        }
        val atualizando = launch { vm.atualizarPai("1") }
        yield()
        api.filhosEspera?.complete(Unit)
        expandindo.join()
        atualizando.join()
        assertEquals(listOf("f1"), vm.estado.value.filhos["1"]?.map { it.id })
    }

    @Test
    fun aplicarLoteComFalhaParcialMantemSelecao() = runTest {
        api.paginas = listOf(listOf(tarefa("1"), tarefa("2")))
        api.loteResposta = AcoesTarefasLoteResponse(
            aplicadas = listOf(TarefaLoteItemResponse("1", "T1")),
            falhas = listOf(TarefaLoteFalhaResponse("2", "T2", "bloqueada")),
        )
        val vm = vm(backgroundScope)
        vm.recarregar()
        vm.selecionarVisiveis()
        vm.aplicarLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR))
        assertEquals(1, vm.estado.value.loteResultado?.falhas?.size)
        assertTrue(vm.estado.value.selecionadas.isEmpty())
    }
}
