package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.Autenticador
import com.controlerotina.mobile.api.BlocoExecucao
import com.controlerotina.mobile.api.BlocoPlano
import com.controlerotina.mobile.api.CapacidadeResolvida
import com.controlerotina.mobile.api.CapacidadeSemanal
import com.controlerotina.mobile.api.CriarCapacidadeSemanalItem
import com.controlerotina.mobile.api.DiaSemana
import com.controlerotina.mobile.api.OrigemCapacidade
import com.controlerotina.mobile.api.CriarDecidirRequest
import com.controlerotina.mobile.api.CriarProjetoRequest
import com.controlerotina.mobile.api.CriarTarefaRequest
import com.controlerotina.mobile.api.FiltroTarefas
import com.controlerotina.mobile.api.ItemDecidir
import com.controlerotina.mobile.api.Projeto
import com.controlerotina.mobile.api.PromoverDecidirRequest
import com.controlerotina.mobile.api.StatusProjeto
import com.controlerotina.mobile.api.Execucao
import com.controlerotina.mobile.api.ExecucoesDoDia
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.ItemExecucao
import com.controlerotina.mobile.api.MeResponse
import com.controlerotina.mobile.api.MetricaDia
import com.controlerotina.mobile.api.OrigemBloco
import com.controlerotina.mobile.api.MetadadosPagina
import com.controlerotina.mobile.api.PaginaTarefas
import com.controlerotina.mobile.api.Plano
import com.controlerotina.mobile.api.GithubSugestao
import com.controlerotina.mobile.api.PreviaIssueGithub
import com.controlerotina.mobile.api.Prioridade
import com.controlerotina.mobile.api.ProblemDetail
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.api.StatusExecucao
import com.controlerotina.mobile.api.StatusGithubSugestao
import com.controlerotina.mobile.api.StatusPlano
import com.controlerotina.mobile.api.StatusTarefa
import com.controlerotina.mobile.api.AcoesTarefasLoteRequest
import com.controlerotina.mobile.api.AcoesTarefasLoteResponse
import com.controlerotina.mobile.api.PreviaExclusaoLoteRequest
import com.controlerotina.mobile.api.PreviaExclusaoLoteResponse
import com.controlerotina.mobile.api.Tarefa
import com.controlerotina.mobile.api.TarefaResumo
import com.controlerotina.mobile.api.XpConclusao
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

const val HOJE = "2026-11-12"

fun bloco(id: String, ordem: Int, titulo: String = "T$id") = BlocoPlano(
    id = id, duracaoMinutos = 30, ordem = ordem, origem = OrigemBloco.TAREFA, tarefaId = "t$id",
    tarefa = TarefaResumo(id = "t$id", titulo = titulo),
)

fun plano(status: StatusPlano, vararg blocos: BlocoPlano, conflito: Boolean = false) = Plano(
    id = "p1", data = HOJE, status = status, temConflito = conflito,
    mensagem = if (conflito) "Nem tudo coube" else null, blocos = blocos.toList(),
)

fun execucao(id: String, status: StatusExecucao, blocoId: String = "b1", xp: Int = 0) = Execucao(
    id = id, blocoPlanoId = blocoId, status = status, iniciadoEm = "2026-11-12T10:00:00Z",
    xp = if (xp > 0) XpConclusao(ganhoNesteRequest = xp) else null,
)

fun tarefa(
    id: String,
    restante: Int = 60,
    status: StatusTarefa = StatusTarefa.PENDENTE,
    bloqueada: Boolean = false,
    temFilhos: Boolean = false,
    deletada: Boolean = false,
    parentId: String? = null,
    projetoId: String? = null,
) = Tarefa(
    id = id, titulo = "Tarefa $id", status = status, duracaoMinutos = 60, restanteMinutos = restante,
    bloqueada = bloqueada, temFilhos = temFilhos, deletada = deletada, parentId = parentId, projetoId = projetoId,
)

fun projeto(id: String, status: StatusProjeto = StatusProjeto.ATIVO) = Projeto(id = id, nome = "Projeto $id", status = status)

fun itemDecidir(id: String, decidirAte: String? = null, tarefaId: String? = null) =
    ItemDecidir(id = id, titulo = "Item $id", decidirAte = decidirAte, tarefaId = tarefaId)

fun sugestaoGithub(
    id: String,
    projetoId: String = "p1",
    projetoNome: String = "Projeto $projetoId",
    repo: String = "dono/repo",
    numero: Int = 7,
    url: String = "https://github.com/$repo/issues/$numero",
) = GithubSugestao(
    id = id,
    projetoId = projetoId,
    projetoNome = projetoNome,
    githubRepo = repo,
    githubIssueNumero = numero,
    githubIssueId = numero.toLong(),
    titulo = "Sugestão $id",
    corpo = "",
    url = url,
    status = StatusGithubSugestao.PENDENTE,
    createdAt = "2026-11-12T10:00:00Z",
    updatedAt = "2026-11-12T10:00:00Z",
)

fun habitoForm(id: String) = com.controlerotina.mobile.api.Habito(
    id = id, titulo = "Alongar", tipo = com.controlerotina.mobile.api.TipoHabito.TEMPO,
    status = com.controlerotina.mobile.api.StatusHabito.ATIVO,
    diasSemana = listOf(DiaSemana.SEGUNDA, DiaSemana.QUARTA), duracaoMinutos = 30,
)

fun erroHttp(status: Int, detalhe: String = "Recusado", titulo: String? = null) =
    ApiErro.Http(status, ProblemDetail(status = status, title = titulo, detail = detalhe))

fun capacidade(dia: DiaSemana, horas: Int, ativo: Boolean = true) =
    CapacidadeSemanal(id = "c-${dia.name}", diaSemana = dia, horas = horas, ativo = ativo)

/** API em memória; cada campo pode ser trocado pelo teste. */
class FakeRotinaApi : RotinaApi {
    val chamadas = mutableListOf<String>()

    var planoAtual: Plano? = null
    var gerado: Plano = plano(StatusPlano.RASCUNHO, bloco("b1", 1))
    var itensExecucao: List<ItemExecucao> = emptyList()
    var habitos: List<HabitoDoDia> = emptyList()
    /** Lista por data; ausente cai em [habitos]. */
    var habitosPorData: Map<String, List<HabitoDoDia>> = emptyMap()
    var paginas: List<List<Tarefa>> = emptyList()
    var falhaEm: Map<String, Throwable> = emptyMap()
    var xpConclusao = 0
    var tarefaPorId: (String) -> Tarefa = { com.controlerotina.mobile.estado.tarefa(it) }

    private fun registrar(nome: String) {
        chamadas += nome
        falhaEm[nome.substringBefore(':')]?.let { throw it }
    }

    override suspend fun me(): MeResponse = MeResponse("x@y.z").also { registrar("me") }

    var sessoes: List<com.controlerotina.mobile.api.SessaoConta> = emptyList()
    var falhaSessoes: ApiErro? = null
    var antesDeListarSessoes: (suspend () -> Unit)? = null
    override suspend fun listarSessoes(): List<com.controlerotina.mobile.api.SessaoConta> {
        registrar("listarSessoes")
        antesDeListarSessoes?.invoke()
        falhaSessoes?.let { throw it }
        return sessoes
    }
    override suspend fun encerrarSessao(id: String) {
        registrar("encerrarSessao:$id")
        sessoes = sessoes.filter { it.id != id }
    }
    var falhaEncerrarOutras: ApiErro? = null
    override suspend fun encerrarOutrasSessoes() {
        registrar("encerrarOutras")
        falhaEncerrarOutras?.let { throw it }
        sessoes = sessoes.filter { it.atual }
    }

    var conteudoExport: ByteArray = """{"versao":1}""".encodeToByteArray()

    override suspend fun exportarDados(): ByteArray { registrar("exportar"); return conteudoExport }
    override suspend fun excluirConta(senhaAtual: String) { registrar("excluirConta:$senhaAtual") }

    override suspend fun plano(data: String): Plano? { registrar("plano:$data"); return planoAtual }
    override suspend fun gerarPlano(data: String): Plano { registrar("gerar:$data"); planoAtual = gerado; return gerado }
    override suspend fun aprovarPlano(id: String): Plano {
        registrar("aprovar:$id")
        val aprovado = planoAtual!!.copy(status = StatusPlano.APROVADO)
        planoAtual = aprovado
        return aprovado
    }

    override suspend fun execucoes(data: String): ExecucoesDoDia { registrar("execucoes:$data"); return ExecucoesDoDia(itensExecucao) }

    override suspend fun iniciarBloco(blocoId: String): Execucao {
        registrar("iniciarBloco:$blocoId")
        val exec = execucao("e-$blocoId", StatusExecucao.EM_ANDAMENTO, blocoId)
        itensExecucao = itensExecucao.filter { it.bloco.id != blocoId } +
            ItemExecucao(BlocoExecucao(blocoId, 30, 1), TarefaResumo("t", "T$blocoId"), null, exec)
        return exec
    }

    override suspend fun concluirExecucao(id: String): Execucao {
        registrar("concluir:$id")
        return execucao(id, StatusExecucao.CONCLUIDO, xp = xpConclusao)
    }

    override suspend fun abortarExecucao(id: String): Execucao {
        registrar("abortar:$id")
        return execucao(id, StatusExecucao.ABORTADO)
    }

    val filtros = mutableListOf<FiltroTarefas>()
    /** Filhos por pai (`parentId`) e tarefas por projeto (`projetoId`). */
    var filhosDe: Map<String, List<Tarefa>> = emptyMap()
    var tarefasDoProjeto: Map<String, List<Tarefa>> = emptyMap()

    var tarefasEspera: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var filhosEspera: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    override suspend fun tarefas(pagina: Int, tamanho: Int, filtro: FiltroTarefas): PaginaTarefas {
        filtros += filtro
        filtro.parentId?.let {
            registrar("filhos:$it")
            filhosEspera?.await()
            return PaginaTarefas(filhosDe[it].orEmpty(), MetadadosPagina(number = 0, totalPages = 1))
        }
        filtro.projetoId?.let { registrar("tarefasProjeto:$it"); return PaginaTarefas(tarefasDoProjeto[it].orEmpty(), MetadadosPagina(number = 0, totalPages = 1)) }
        registrar("tarefas:$pagina")
        tarefasEspera?.await()
        val conteudo = paginas.getOrElse(pagina) { emptyList() }
        return PaginaTarefas(conteudo, MetadadosPagina(number = pagina, totalPages = paginas.size))
    }

    val patches = mutableListOf<Pair<String, JsonObject>>()
    override suspend fun atualizarTarefa(id: String, campos: JsonObject): Tarefa {
        registrar("patchTarefa:$id")
        patches += id to campos
        val atual = tarefaPorId(id)
        return atual.copy(titulo = campos["titulo"]?.jsonPrimitive?.content ?: atual.titulo)
    }

    override suspend fun tarefa(id: String): Tarefa { registrar("tarefa:$id"); return tarefaPorId(id) }

    var previaIssue = PreviaIssueGithub(repo = "dono/app", privado = false, titulo = "Tarefa", corpo = "")
    val issuesCriadas = mutableListOf<Triple<String, String, String>>()
    override suspend fun previaIssueGithub(id: String): PreviaIssueGithub { registrar("previaIssue:$id"); return previaIssue }
    override suspend fun criarIssueGithub(id: String, titulo: String, corpo: String): Tarefa {
        registrar("criarIssue:$id")
        issuesCriadas += Triple(id, titulo, corpo)
        return tarefaPorId(id).copy(
            githubRepo = previaIssue.repo,
            githubIssueNumero = 42,
            githubIssueUrl = "https://github.com/${previaIssue.repo}/issues/42",
        )
    }

    var sugestoes: List<GithubSugestao> = emptyList()
    val aceitesSugestao = mutableListOf<Triple<String, Int?, Prioridade?>>()
    val descartesSugestao = mutableListOf<String>()

    override suspend fun listarSugestoesGithub(projetoId: String?): List<GithubSugestao> {
        registrar("listarSugestoes:${projetoId ?: "-"}")
        return if (projetoId == null) sugestoes else sugestoes.filter { it.projetoId == projetoId }
    }

    override suspend fun aceitarSugestaoGithub(id: String, duracaoMinutos: Int?, prioridade: Prioridade?): Tarefa {
        registrar("aceitarSugestao:$id")
        aceitesSugestao += Triple(id, duracaoMinutos, prioridade)
        sugestoes = sugestoes.filter { it.id != id }
        return tarefa("t-$id").copy(titulo = "De sugestão $id")
    }

    override suspend fun descartarSugestaoGithub(id: String) {
        registrar("descartarSugestao:$id")
        descartesSugestao += id
        sugestoes = sugestoes.filter { it.id != id }
    }

    var criadas = mutableListOf<CriarTarefaRequest>()
    var criarEspera: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    override suspend fun criarTarefa(pedido: CriarTarefaRequest): Tarefa {
        registrar("criar")
        criarEspera?.await()
        criadas += pedido
        return com.controlerotina.mobile.estado.tarefa("nova").copy(
            titulo = pedido.titulo, parentId = pedido.parentId, projetoId = pedido.projetoId,
        )
    }

    var iniciarEspera: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    override suspend fun iniciarTarefa(id: String, duracaoMinutos: Int, data: String): Execucao {
        registrar("iniciarTarefa:$id:$duracaoMinutos")
        iniciarEspera?.await()
        return execucao("e-$id", StatusExecucao.EM_ANDAMENTO)
    }

    override suspend fun concluirTarefaDireto(id: String, duracaoMinutos: Int, data: String): Execucao {
        registrar("concluirTarefa:$id:$duracaoMinutos")
        return execucao("e-$id", StatusExecucao.CONCLUIDO, xp = xpConclusao)
    }

    var loteResposta = AcoesTarefasLoteResponse()
    var ultimoLote: AcoesTarefasLoteRequest? = null
    var loteEspera: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    override suspend fun acoesTarefasLote(pedido: AcoesTarefasLoteRequest): AcoesTarefasLoteResponse {
        registrar("lote:${pedido.acao}")
        ultimoLote = pedido
        loteEspera?.await()
        return loteResposta
    }

    var previaTotal = 1
    var ultimaPrevia: PreviaExclusaoLoteRequest? = null
    override suspend fun previaExclusaoLote(pedido: PreviaExclusaoLoteRequest): PreviaExclusaoLoteResponse {
        registrar("previa-exclusao")
        ultimaPrevia = pedido
        return PreviaExclusaoLoteResponse(previaTotal)
    }

    override suspend fun habitosDoDia(data: String): List<HabitoDoDia> { registrar("habitos:$data"); return habitosPorData[data] ?: habitos }

    override suspend fun iniciarHabito(id: String, data: String): Execucao {
        registrar("iniciarHabito:$id")
        return execucao("eh-$id", StatusExecucao.EM_ANDAMENTO)
    }

    override suspend fun concluirHabitoDireto(id: String, data: String): Execucao {
        registrar("concluirHabito:$id")
        habitos = habitos.map { if (it.id == id) it.copy(cumprido = true, streakAtual = it.streakAtual + 1) else it }
        return execucao("eh-$id", StatusExecucao.CONCLUIDO, xp = xpConclusao)
    }

    // ---- Formulário de hábito (H-06) ----
    var habitoPorId: (String) -> com.controlerotina.mobile.api.Habito = { habitoForm(it) }
    var tagsDisponiveis: List<com.controlerotina.mobile.api.Tag> = emptyList()
    var objetivosDisponiveis: List<com.controlerotina.mobile.api.Objetivo> = emptyList()
    val habitosCriados = mutableListOf<com.controlerotina.mobile.api.CriarHabitoRequest>()
    val habitosAtualizados = mutableListOf<Pair<String, JsonObject>>()
    val habitosExcluidos = mutableListOf<String>()
    /** Roda dentro de criar/atualizar/excluir hábito (segura a chamada para testar duplo toque). */
    var gateHabito: (suspend () -> Unit)? = null

    override suspend fun habito(id: String): com.controlerotina.mobile.api.Habito { registrar("habito:$id"); return habitoPorId(id) }

    override suspend fun criarHabito(pedido: com.controlerotina.mobile.api.CriarHabitoRequest): com.controlerotina.mobile.api.Habito {
        registrar("criarHabito")
        gateHabito?.invoke()
        habitosCriados += pedido
        return habitoForm("novo").copy(titulo = pedido.titulo)
    }

    override suspend fun atualizarHabito(id: String, campos: JsonObject): com.controlerotina.mobile.api.Habito {
        registrar("patchHabito:$id")
        gateHabito?.invoke()
        habitosAtualizados += id to campos
        return habitoPorId(id)
    }

    override suspend fun excluirHabito(id: String) {
        registrar("excluirHabito:$id")
        gateHabito?.invoke()
        habitosExcluidos += id
    }

    override suspend fun listarTags(): List<com.controlerotina.mobile.api.Tag> { registrar("tags"); return tagsDisponiveis }

    override suspend fun listarObjetivosAtivos(): List<com.controlerotina.mobile.api.Objetivo> {
        registrar("objetivos")
        return objetivosDisponiveis
    }

    // ---- Métrica ----
    /** Valor de cada hábito de métrica no "servidor"; parte do `valor` de [habitos]. */
    val metricaPorHabito: MutableMap<String, Int> = mutableMapOf()

    /** Se definido, roda dentro de cada chamada de métrica (permite segurá-la para testar toques em fila). */
    var gateMetrica: (suspend () -> Unit)? = null
    var maximoConcorrenteMetrica = 0
    private var emVooMetrica = 0

    private suspend fun comGate(): Unit {
        emVooMetrica += 1
        maximoConcorrenteMetrica = maxOf(maximoConcorrenteMetrica, emVooMetrica)
        try { gateMetrica?.invoke() } finally { emVooMetrica -= 1 }
    }

    /** Progresso de XP devolvido nas respostas de métrica (nulo = sem `progresso`). */
    var progressoMetrica: com.controlerotina.mobile.api.XpProgresso? = null

    private fun respostaMetrica(id: String, valor: Int): MetricaDia {
        val meta = habitos.firstOrNull { it.id == id }?.metaDiaria ?: 20
        val xpAnterior = com.controlerotina.mobile.dominio.xpMetricaDia(valorNoServidor(id), meta)
        metricaPorHabito[id] = valor
        return MetricaDia(
            habitoId = id, data = HOJE, valor = valor, metaDia = meta,
            estado = com.controlerotina.mobile.dominio.estadoMetrica(valor, meta),
            superou = valor > meta, xpDoDia = com.controlerotina.mobile.dominio.xpMetricaDia(valor, meta),
            xpAnterior = xpAnterior, progresso = progressoMetrica,
        )
    }

    private fun valorNoServidor(id: String) = metricaPorHabito[id] ?: habitos.firstOrNull { it.id == id }?.valor ?: 0

    override suspend fun lancarMetrica(id: String, delta: Int): MetricaDia {
        registrar("lancarMetrica:$id:$delta")
        comGate()
        return respostaMetrica(id, (valorNoServidor(id) + delta).coerceAtLeast(0))
    }

    override suspend fun definirValorMetrica(id: String, valor: Int): MetricaDia {
        registrar("definirValorMetrica:$id:$valor")
        comGate()
        return respostaMetrica(id, valor)
    }

    // ---- Projetos ----
    var projetosPorStatus: Map<StatusProjeto, List<Projeto>> = emptyMap()
    val projetosCriados = mutableListOf<CriarProjetoRequest>()

    override suspend fun projetos(status: StatusProjeto): List<Projeto> {
        registrar("projetos:$status")
        return projetosPorStatus[status].orEmpty()
    }

    override suspend fun projeto(id: String): Projeto {
        registrar("projeto:$id")
        return projetosPorStatus.values.flatten().firstOrNull { it.id == id } ?: com.controlerotina.mobile.estado.projeto(id)
    }

    override suspend fun criarProjeto(pedido: CriarProjetoRequest): Projeto {
        registrar("criarProjeto")
        projetosCriados += pedido
        return Projeto(id = "novo", nome = pedido.nome, descricao = pedido.descricao)
    }

    override suspend fun atualizarProjeto(id: String, campos: JsonObject): Projeto {
        registrar("patchProjeto:$id")
        patches += id to campos
        return Projeto(id = id, nome = campos["nome"]?.jsonPrimitive?.content ?: "Projeto $id")
    }

    override suspend fun arquivarProjeto(id: String): Projeto {
        registrar("arquivar:$id")
        return com.controlerotina.mobile.estado.projeto(id, StatusProjeto.ARQUIVADO)
    }

    override suspend fun reativarProjeto(id: String): Projeto {
        registrar("reativar:$id")
        return com.controlerotina.mobile.estado.projeto(id, StatusProjeto.ATIVO)
    }

    // ---- Decidir ----
    var abertos: List<ItemDecidir> = emptyList()
    var decididos: List<ItemDecidir> = emptyList()
    val decidirCriados = mutableListOf<CriarDecidirRequest>()
    val promocoes = mutableListOf<Pair<String, PromoverDecidirRequest>>()

    override suspend fun decidir(promovidos: Boolean): List<ItemDecidir> {
        registrar("decidir:$promovidos")
        return if (promovidos) decididos else abertos
    }

    override suspend fun criarDecidir(pedido: CriarDecidirRequest): ItemDecidir {
        registrar("criarDecidir")
        decidirCriados += pedido
        return ItemDecidir(id = "novo", titulo = pedido.titulo, decidirAte = pedido.decidirAte)
    }

    override suspend fun atualizarDecidir(id: String, campos: JsonObject): ItemDecidir {
        registrar("patchDecidir:$id")
        patches += id to campos
        return ItemDecidir(id = id, titulo = campos["titulo"]?.jsonPrimitive?.content ?: "Item $id")
    }

    override suspend fun excluirDecidir(id: String) {
        registrar("excluirDecidir:$id")
    }

    override suspend fun promoverDecidir(id: String, pedido: PromoverDecidirRequest): ItemDecidir {
        registrar("promover:$id")
        promocoes += id to pedido
        return ItemDecidir(id = id, titulo = "Item $id", tarefaId = "t-$id")
    }

    // ---- Capacidade ----
    /** Padrão: o dia tem 4h (a guarda não dispara). */
    var horasResolvidas: Int? = 4
    var semana: List<CapacidadeSemanal> = emptyList()
    val criadasSemana = mutableListOf<List<CriarCapacidadeSemanalItem>>()
    val atualizadasSemana = mutableListOf<Pair<String, Int>>()
    /** Atraso virtual na gravação, para simular chamada concorrente. */
    var atrasoGravacaoMs = 0L

    override suspend fun capacidadesSemanais(): List<CapacidadeSemanal> { registrar("semana"); return semana }

    override suspend fun criarCapacidadesSemanais(itens: List<CriarCapacidadeSemanalItem>): List<CapacidadeSemanal> {
        if (atrasoGravacaoMs > 0) delay(atrasoGravacaoMs)
        registrar("criarSemana")
        criadasSemana += itens
        val novas = itens.map { capacidade(it.diaSemana, it.horas) }
        semana = semana + novas
        return novas
    }

    override suspend fun atualizarCapacidadeSemanal(id: String, horas: Int): CapacidadeSemanal {
        registrar("patchSemana:$id")
        atualizadasSemana += id to horas
        val atual = semana.first { it.id == id }.copy(horas = horas)
        semana = semana.map { if (it.id == id) atual else it }
        return atual
    }

    override suspend fun capacidadeResolvida(dataDe: String, dataAte: String): List<CapacidadeResolvida> {
        registrar("resolvida:$dataDe")
        val origem = if (horasResolvidas == null) OrigemCapacidade.VAZIO else OrigemCapacidade.SEMANAL
        return listOf(CapacidadeResolvida(dataDe, horasResolvidas, origem))
    }
}

class FakeAutenticador : Autenticador {
    override val sessaoExpirada = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val contaExcluida = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    var guardada = false
    var restaura: () -> Boolean = { true }
    var loginFalha: Throwable? = null
    var logoutFalha: Throwable? = null
    var logouts = 0

    override suspend fun temSessaoGuardada() = guardada
    override suspend fun login(email: String, senha: String) { loginFalha?.let { throw it } }
    override suspend fun restaurar() = restaura()
    override suspend fun logout() {
        logouts++
        logoutFalha?.let { throw it }
    }
}

fun sessaoStore(api: RotinaApi, prefs: PreferenciasEmMemoria = PreferenciasEmMemoria()) =
    SessaoAtivaStore(api, prefs) { HOJE }
