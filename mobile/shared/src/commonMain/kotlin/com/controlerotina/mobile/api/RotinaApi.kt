package com.controlerotina.mobile.api

import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

/** Rotas da API que o app usa. As telas dependem desta interface, e os testes usam fakes. */
interface RotinaApi {
    suspend fun me(): MeResponse

    suspend fun listarSessoes(): List<SessaoConta>
    suspend fun encerrarSessao(id: String)
    suspend fun encerrarOutrasSessoes()

    /** `GET /me/export`: todos os dados do titular em JSON (LGPD). */
    suspend fun exportarDados(): ByteArray

    /** `DELETE /me`: exclui a conta e tudo dela. Irreversível. */
    suspend fun excluirConta(senhaAtual: String)

    suspend fun plano(data: String): Plano?
    suspend fun gerarPlano(data: String): Plano
    suspend fun aprovarPlano(id: String): Plano

    suspend fun execucoes(data: String): ExecucoesDoDia
    suspend fun iniciarBloco(blocoId: String): Execucao
    suspend fun concluirExecucao(id: String): Execucao
    suspend fun abortarExecucao(id: String): Execucao

    suspend fun tarefas(pagina: Int, tamanho: Int, filtro: FiltroTarefas = FiltroTarefas()): PaginaTarefas
    suspend fun tarefa(id: String): Tarefa
    suspend fun criarTarefa(pedido: CriarTarefaRequest): Tarefa

    /** `PATCH` parcial: [campos] só com o que mudou; `JsonNull` limpa o campo (design D6b). */
    suspend fun atualizarTarefa(id: String, campos: JsonObject): Tarefa
    suspend fun previaIssueGithub(id: String): PreviaIssueGithub
    suspend fun criarIssueGithub(id: String, titulo: String, corpo: String): Tarefa

    /** `GET /integracoes/github/sugestoes` — só pendentes do titular; filtro opcional por projeto. */
    suspend fun listarSugestoesGithub(projetoId: String? = null): List<GithubSugestao>

    /** `POST …/sugestoes/{id}/aceitar` → 201 com a tarefa criada. */
    suspend fun aceitarSugestaoGithub(id: String, duracaoMinutos: Int? = null, prioridade: Prioridade? = null): Tarefa

    /** `POST …/sugestoes/{id}/descartar` → 204. */
    suspend fun descartarSugestaoGithub(id: String)

    suspend fun iniciarTarefa(id: String, duracaoMinutos: Int, data: String): Execucao
    suspend fun concluirTarefaDireto(id: String, duracaoMinutos: Int, data: String): Execucao
    suspend fun acoesTarefasLote(pedido: AcoesTarefasLoteRequest): AcoesTarefasLoteResponse
    suspend fun previaExclusaoLote(pedido: PreviaExclusaoLoteRequest): PreviaExclusaoLoteResponse

    suspend fun habitosDoDia(data: String): List<HabitoDoDia>
    suspend fun iniciarHabito(id: String, data: String): Execucao
    suspend fun concluirHabitoDireto(id: String, data: String): Execucao

    /** `POST /habitos/{id}/metrica/lancamentos`: soma [delta] (pode ser negativo) ao valor de hoje. */
    suspend fun lancarMetrica(id: String, delta: Int): MetricaDia

    /** `PUT /habitos/{id}/metrica/dia`: define o valor exato de hoje. */
    suspend fun definirValorMetrica(id: String, valor: Int): MetricaDia

    /** `GET /habitos/{id}`. */
    suspend fun habito(id: String): Habito

    suspend fun criarHabito(pedido: CriarHabitoRequest): Habito

    /** `PATCH /habitos/{id}`: [campos] com `JsonNull` limpa o horário (o `null` do modelo seria omitido). */
    suspend fun atualizarHabito(id: String, campos: JsonObject): Habito

    /** `DELETE /habitos/{id}` → 204 (exclusão lógica). */
    suspend fun excluirHabito(id: String)

    /** `GET /tags` (lista simples). */
    suspend fun listarTags(): List<Tag>

    /** `GET /objetivos?status=ATIVO`, numa página só. */
    suspend fun listarObjetivosAtivos(): List<Objetivo>

    suspend fun projetos(status: StatusProjeto): List<Projeto>
    suspend fun projeto(id: String): Projeto
    suspend fun criarProjeto(pedido: CriarProjetoRequest): Projeto
    suspend fun atualizarProjeto(id: String, campos: JsonObject): Projeto
    suspend fun arquivarProjeto(id: String): Projeto
    suspend fun reativarProjeto(id: String): Projeto

    suspend fun decidir(promovidos: Boolean): List<ItemDecidir>
    suspend fun criarDecidir(pedido: CriarDecidirRequest): ItemDecidir
    suspend fun atualizarDecidir(id: String, campos: JsonObject): ItemDecidir
    suspend fun excluirDecidir(id: String)
    suspend fun promoverDecidir(id: String, pedido: PromoverDecidirRequest): ItemDecidir

    suspend fun capacidadesSemanais(): List<CapacidadeSemanal>
    suspend fun criarCapacidadesSemanais(itens: List<CriarCapacidadeSemanalItem>): List<CapacidadeSemanal>
    suspend fun atualizarCapacidadeSemanal(id: String, horas: Int): CapacidadeSemanal
    suspend fun capacidadeResolvida(dataDe: String, dataAte: String): List<CapacidadeResolvida>
}

/** Listas curtas (projetos, Decidir) vêm numa página só, grande o bastante para o uso real. */
const val TAMANHO_LISTA_CURTA = 100

/** Status considerados "abertos" na lista de tarefas do app. */
val STATUS_ABERTOS = listOf(StatusTarefa.PENDENTE, StatusTarefa.EM_PROGRESSO, StatusTarefa.ATRASADA)

class KtorRotinaApi(private val http: ApiHttp) : RotinaApi {

    override suspend fun me() = http.requisitar(HttpMethod.Get, "/me", MeResponse.serializer())

    override suspend fun listarSessoes() =
        http.requisitar(HttpMethod.Get, "/auth/sessoes", ListSerializer(SessaoConta.serializer()))

    override suspend fun encerrarSessao(id: String) =
        http.enviar(HttpMethod.Delete, "/auth/sessoes/${id.encodeURLPathPart()}")

    override suspend fun encerrarOutrasSessoes() = http.enviar(HttpMethod.Post, "/auth/sessoes/revogar-outras")

    override suspend fun exportarDados(): ByteArray = http.baixar("/me/export")

    override suspend fun excluirConta(senhaAtual: String) = http.enviar(
        HttpMethod.Delete,
        "/me",
        corpo = jsonApi.encodeToString(ExcluirContaRequest.serializer(), ExcluirContaRequest(senhaAtual)),
    )

    override suspend fun plano(data: String) =
        http.requisitarOuNulo(HttpMethod.Get, "/planos", Plano.serializer(), mapOf("data" to data))

    override suspend fun gerarPlano(data: String) =
        http.requisitar(HttpMethod.Post, "/planos/gerar", Plano.serializer(), mapOf("data" to data))

    override suspend fun aprovarPlano(id: String) =
        http.requisitar(HttpMethod.Post, "/planos/$id/aprovar", Plano.serializer())

    override suspend fun execucoes(data: String) =
        http.requisitar(HttpMethod.Get, "/execucoes", ExecucoesDoDia.serializer(), mapOf("data" to data))

    override suspend fun iniciarBloco(blocoId: String) = http.requisitar(
        HttpMethod.Post,
        "/execucoes/iniciar",
        Execucao.serializer(),
        corpo = jsonApi.encodeToString(IniciarExecucaoRequest.serializer(), IniciarExecucaoRequest(blocoId)),
    )

    override suspend fun concluirExecucao(id: String) =
        http.requisitar(HttpMethod.Post, "/execucoes/$id/concluir", Execucao.serializer())

    override suspend fun abortarExecucao(id: String) =
        http.requisitar(HttpMethod.Post, "/execucoes/$id/abortar", Execucao.serializer())

    override suspend fun tarefas(pagina: Int, tamanho: Int, filtro: FiltroTarefas) = http.requisitar(
        HttpMethod.Get,
        "/tarefas",
        PaginaTarefas.serializer(),
        mapOf(
            "page" to pagina,
            "size" to tamanho,
            "status" to filtro.status.map { it.name },
            "somenteRaizes" to filtro.somenteRaizes.takeIf { it },
            "parentId" to filtro.parentId,
            "projetoId" to filtro.projetoId,
            "prazoDe" to filtro.prazoDe,
            "prazoAte" to filtro.prazoAte,
        ),
    )

    override suspend fun atualizarTarefa(id: String, campos: JsonObject) = http.requisitar(
        HttpMethod.Patch,
        "/tarefas/$id",
        Tarefa.serializer(),
        corpo = jsonApi.encodeToString(JsonObject.serializer(), campos),
    )

    override suspend fun tarefa(id: String) = http.requisitar(HttpMethod.Get, "/tarefas/$id", Tarefa.serializer())

    override suspend fun criarTarefa(pedido: CriarTarefaRequest) = http.requisitar(
        HttpMethod.Post,
        "/tarefas",
        Tarefa.serializer(),
        corpo = jsonApi.encodeToString(CriarTarefaRequest.serializer(), pedido),
    )

    override suspend fun previaIssueGithub(id: String) =
        http.requisitar(HttpMethod.Get, "/tarefas/$id/github-issue/previa", PreviaIssueGithub.serializer())

    override suspend fun criarIssueGithub(id: String, titulo: String, corpo: String) = http.requisitar(
        HttpMethod.Post,
        "/tarefas/$id/github-issue",
        Tarefa.serializer(),
        corpo = jsonApi.encodeToString(CriarIssueGithubRequest.serializer(), CriarIssueGithubRequest(titulo, corpo)),
    )

    override suspend fun listarSugestoesGithub(projetoId: String?) = http.requisitar(
        HttpMethod.Get,
        "/integracoes/github/sugestoes",
        ListSerializer(GithubSugestao.serializer()),
        mapOf("projetoId" to projetoId),
    )

    override suspend fun aceitarSugestaoGithub(id: String, duracaoMinutos: Int?, prioridade: Prioridade?) = http.requisitar(
        HttpMethod.Post,
        "/integracoes/github/sugestoes/$id/aceitar",
        Tarefa.serializer(),
        corpo = jsonApi.encodeToString(
            AceitarSugestaoRequest.serializer(),
            AceitarSugestaoRequest(duracaoMinutos, prioridade),
        ),
    )

    override suspend fun descartarSugestaoGithub(id: String) =
        http.enviar(HttpMethod.Post, "/integracoes/github/sugestoes/$id/descartar")

    override suspend fun iniciarTarefa(id: String, duracaoMinutos: Int, data: String) = http.requisitar(
        HttpMethod.Post,
        "/tarefas/$id/iniciar",
        Execucao.serializer(),
        corpo = jsonApi.encodeToString(SessaoTarefaRequest.serializer(), SessaoTarefaRequest(duracaoMinutos, data)),
    )

    override suspend fun concluirTarefaDireto(id: String, duracaoMinutos: Int, data: String) = http.requisitar(
        HttpMethod.Post,
        "/tarefas/$id/concluir-direto",
        Execucao.serializer(),
        corpo = jsonApi.encodeToString(SessaoTarefaRequest.serializer(), SessaoTarefaRequest(duracaoMinutos, data)),
    )

    override suspend fun acoesTarefasLote(pedido: AcoesTarefasLoteRequest) = http.requisitar(
        HttpMethod.Post,
        "/tarefas/lote",
        AcoesTarefasLoteResponse.serializer(),
        corpo = jsonApi.encodeToString(AcoesTarefasLoteRequest.serializer(), pedido),
    )

    override suspend fun previaExclusaoLote(pedido: PreviaExclusaoLoteRequest) = http.requisitar(
        HttpMethod.Post,
        "/tarefas/lote/previa-exclusao",
        PreviaExclusaoLoteResponse.serializer(),
        corpo = jsonApi.encodeToString(PreviaExclusaoLoteRequest.serializer(), pedido),
    )

    override suspend fun habitosDoDia(data: String) = http.requisitar(
        HttpMethod.Get,
        "/habitos/do-dia",
        ListSerializer(HabitoDoDia.serializer()),
        mapOf("data" to data),
    )

    override suspend fun iniciarHabito(id: String, data: String) =
        http.requisitar(HttpMethod.Post, "/habitos/$id/iniciar", Execucao.serializer(), mapOf("data" to data))

    override suspend fun concluirHabitoDireto(id: String, data: String) =
        http.requisitar(HttpMethod.Post, "/habitos/$id/concluir-direto", Execucao.serializer(), mapOf("data" to data))

    override suspend fun lancarMetrica(id: String, delta: Int) = http.requisitar(
        HttpMethod.Post,
        "/habitos/$id/metrica/lancamentos",
        MetricaDia.serializer(),
        corpo = jsonApi.encodeToString(LancarMetricaRequest.serializer(), LancarMetricaRequest(delta)),
    )

    override suspend fun definirValorMetrica(id: String, valor: Int) = http.requisitar(
        HttpMethod.Put,
        "/habitos/$id/metrica/dia",
        MetricaDia.serializer(),
        corpo = jsonApi.encodeToString(DefinirValorMetricaRequest.serializer(), DefinirValorMetricaRequest(valor)),
    )

    // ---- Formulário de hábito ----

    override suspend fun habito(id: String) = http.requisitar(HttpMethod.Get, "/habitos/$id", Habito.serializer())

    override suspend fun criarHabito(pedido: CriarHabitoRequest) = http.requisitar(
        HttpMethod.Post,
        "/habitos",
        Habito.serializer(),
        corpo = jsonApi.encodeToString(CriarHabitoRequest.serializer(), pedido),
    )

    override suspend fun atualizarHabito(id: String, campos: JsonObject) = http.requisitar(
        HttpMethod.Patch,
        "/habitos/$id",
        Habito.serializer(),
        corpo = jsonApi.encodeToString(JsonObject.serializer(), campos),
    )

    override suspend fun excluirHabito(id: String) = http.enviar(HttpMethod.Delete, "/habitos/$id")

    override suspend fun listarTags() = http.requisitar(HttpMethod.Get, "/tags", ListSerializer(Tag.serializer()))

    override suspend fun listarObjetivosAtivos() = http.requisitar(
        HttpMethod.Get,
        "/objetivos",
        Pagina.serializer(Objetivo.serializer()),
        mapOf("status" to StatusObjetivo.ATIVO.name, "page" to 0, "size" to TAMANHO_LISTA_CURTA),
    ).content

    // ---- Projetos ----

    override suspend fun projetos(status: StatusProjeto) = http.requisitar(
        HttpMethod.Get,
        "/projetos",
        Pagina.serializer(Projeto.serializer()),
        mapOf("status" to status.name, "page" to 0, "size" to TAMANHO_LISTA_CURTA),
    ).content

    override suspend fun projeto(id: String) = http.requisitar(HttpMethod.Get, "/projetos/$id", Projeto.serializer())

    override suspend fun criarProjeto(pedido: CriarProjetoRequest) = http.requisitar(
        HttpMethod.Post,
        "/projetos",
        Projeto.serializer(),
        corpo = jsonApi.encodeToString(CriarProjetoRequest.serializer(), pedido),
    )

    override suspend fun atualizarProjeto(id: String, campos: JsonObject) = http.requisitar(
        HttpMethod.Patch,
        "/projetos/$id",
        Projeto.serializer(),
        corpo = jsonApi.encodeToString(JsonObject.serializer(), campos),
    )

    override suspend fun arquivarProjeto(id: String) =
        http.requisitar(HttpMethod.Post, "/projetos/$id/arquivar", Projeto.serializer())

    override suspend fun reativarProjeto(id: String) =
        http.requisitar(HttpMethod.Post, "/projetos/$id/reativar", Projeto.serializer())

    // ---- Decidir ----

    override suspend fun decidir(promovidos: Boolean) = http.requisitar(
        HttpMethod.Get,
        "/decidir",
        Pagina.serializer(ItemDecidir.serializer()),
        mapOf("promovidos" to promovidos, "page" to 0, "size" to TAMANHO_LISTA_CURTA),
    ).content

    override suspend fun criarDecidir(pedido: CriarDecidirRequest) = http.requisitar(
        HttpMethod.Post,
        "/decidir",
        ItemDecidir.serializer(),
        corpo = jsonApi.encodeToString(CriarDecidirRequest.serializer(), pedido),
    )

    override suspend fun atualizarDecidir(id: String, campos: JsonObject) = http.requisitar(
        HttpMethod.Patch,
        "/decidir/$id",
        ItemDecidir.serializer(),
        corpo = jsonApi.encodeToString(JsonObject.serializer(), campos),
    )

    override suspend fun excluirDecidir(id: String) = http.enviar(HttpMethod.Delete, "/decidir/$id")

    override suspend fun promoverDecidir(id: String, pedido: PromoverDecidirRequest) = http.requisitar(
        HttpMethod.Post,
        "/decidir/$id/promover",
        ItemDecidir.serializer(),
        corpo = jsonApi.encodeToString(PromoverDecidirRequest.serializer(), pedido),
    )

    // ---- Capacidade ----

    override suspend fun capacidadesSemanais() =
        http.requisitar(HttpMethod.Get, "/capacidades/semanal", ListSerializer(CapacidadeSemanal.serializer()))

    override suspend fun criarCapacidadesSemanais(itens: List<CriarCapacidadeSemanalItem>) = http.requisitar(
        HttpMethod.Post,
        "/capacidades/semanal",
        ListSerializer(CapacidadeSemanal.serializer()),
        corpo = jsonApi.encodeToString(CriarCapacidadeSemanalRequest.serializer(), CriarCapacidadeSemanalRequest(itens)),
    )

    override suspend fun atualizarCapacidadeSemanal(id: String, horas: Int) = http.requisitar(
        HttpMethod.Patch,
        "/capacidades/semanal/$id",
        CapacidadeSemanal.serializer(),
        corpo = jsonApi.encodeToString(AtualizarCapacidadeSemanalRequest.serializer(), AtualizarCapacidadeSemanalRequest(horas)),
    )

    override suspend fun capacidadeResolvida(dataDe: String, dataAte: String) = http.requisitar(
        HttpMethod.Get,
        "/capacidades/resolvida",
        ListSerializer(CapacidadeResolvida.serializer()),
        mapOf("dataDe" to dataDe, "dataAte" to dataAte),
    )
}
