package com.controlerotina.mobile.api

import kotlinx.serialization.Serializable

// Espelho dos records do backend. Instantes e datas chegam como String ISO-8601 e
// são convertidos só onde a tela precisa; campos desconhecidos são ignorados.

@Serializable
data class LoginRequest(val email: String, val senha: String)

@Serializable
data class ExcluirContaRequest(val senhaAtual: String)

@Serializable
data class AccessTokenResponse(val accessToken: String)

@Serializable
data class SessaoConta(
    val id: String,
    val iniciadaEm: String,
    val ultimoUsoEm: String? = null,
    val dispositivo: String? = null,
    val atual: Boolean = false,
)

@Serializable
data class MeResponse(val email: String)

@Serializable
data class ErroCampo(val property: String? = null, val message: String? = null)

@Serializable
data class ProblemDetail(
    val status: Int? = null,
    val title: String? = null,
    val detail: String? = null,
    val errors: List<ErroCampo> = emptyList(),
)

// ---- Plano ----

@Serializable
enum class StatusPlano { RASCUNHO, APROVADO, DESCARTADO, HABITO_AVULSO, TAREFA_AVULSA }

@Serializable
enum class OrigemBloco { TAREFA, HABITO }

@Serializable
enum class StatusTarefa { PENDENTE, EM_PROGRESSO, FINALIZADA, ATRASADA, CANCELADA }

@Serializable
enum class Prioridade { ALTA, MEDIA, BAIXA }

@Serializable
enum class StatusExecucao { NAO_INICIADO, EM_ANDAMENTO, CONCLUIDO, ABORTADO }

@Serializable
data class TarefaResumo(
    val id: String,
    val titulo: String,
    val prioridade: Prioridade? = null,
    val status: StatusTarefa? = null,
    val duracaoMinutos: Int = 0,
    val prazo: String? = null,
    val bloqueada: Boolean = false,
    val projetoNome: String? = null,
)

@Serializable
data class HabitoResumo(
    val id: String,
    val titulo: String,
    val horarioPreferencial: String? = null,
    val streakAtual: Int = 0,
)

@Serializable
data class BlocoPlano(
    val id: String,
    val duracaoMinutos: Int,
    val ordem: Int,
    val origem: OrigemBloco,
    val tarefaId: String? = null,
    val habitoId: String? = null,
    val tarefa: TarefaResumo? = null,
    val habito: HabitoResumo? = null,
    /** HH:mm; só em dia com janela de horário. */
    val horaInicio: String? = null,
    val foraDaJanela: Boolean = false,
) {
    val titulo: String get() = tarefa?.titulo ?: habito?.titulo ?: "Bloco"
}

@Serializable
data class ItemNaoAlocado(
    val tipo: String? = null,
    val id: String,
    val titulo: String,
    val duracaoMinutos: Int = 0,
    val motivo: String? = null,
)

@Serializable
data class Plano(
    val id: String,
    val data: String,
    val versao: Int = 1,
    val status: StatusPlano,
    val temConflito: Boolean = false,
    val mensagem: String? = null,
    val blocos: List<BlocoPlano> = emptyList(),
    val itensNaoAlocados: List<ItemNaoAlocado> = emptyList(),
)

// ---- Execução / XP ----

@Serializable
data class XpProgresso(
    val xpTotal: Int = 0,
    val nivel: Int = 1,
    val xpNoNivel: Int = 0,
    val xpParaProximoNivel: Int = 0,
)

@Serializable
data class XpConclusao(
    val ganhoNesteRequest: Int = 0,
    val progresso: XpProgresso? = null,
)

@Serializable
data class Execucao(
    val id: String? = null,
    val blocoPlanoId: String? = null,
    val status: StatusExecucao,
    val iniciadoEm: String? = null,
    val concluidoEm: String? = null,
    val abortadoEm: String? = null,
    val xp: XpConclusao? = null,
)

@Serializable
data class BlocoExecucao(val id: String, val duracaoMinutos: Int, val ordem: Int)

@Serializable
data class ItemExecucao(
    val bloco: BlocoExecucao,
    val tarefaResumo: TarefaResumo? = null,
    val habitoResumo: HabitoResumo? = null,
    val execucao: Execucao,
) {
    val titulo: String get() = tarefaResumo?.titulo ?: habitoResumo?.titulo ?: "Bloco"
}

@Serializable
data class ExecucoesDoDia(val itens: List<ItemExecucao> = emptyList())

@Serializable
data class IniciarExecucaoRequest(val blocoId: String)

// ---- Tarefas ----

@Serializable
data class Tarefa(
    val id: String,
    val titulo: String,
    val prioridade: Prioridade? = null,
    val prazo: String? = null,
    val status: StatusTarefa,
    val duracaoMinutos: Int = 0,
    val restanteMinutos: Int = 0,
    val deletada: Boolean = false,
    val temFilhos: Boolean = false,
    val bloqueada: Boolean = false,
    val projetoNome: String? = null,
    val descricao: String? = null,
    val projetoId: String? = null,
    val parentId: String? = null,
    val parentTitulo: String? = null,
    val githubRepo: String? = null,
    val githubIssueNumero: Int? = null,
    val githubIssueUrl: String? = null,
    val githubIssueId: Long? = null,
    /** Código da última falha da criação automática de issue (só leitura no app). */
    val githubIssueAutoErro: String? = null,
)

/** Prévia da issue a criar a partir da tarefa: repo, visibilidade atual e texto padrão. */
@Serializable
data class PreviaIssueGithub(
    val repo: String,
    val privado: Boolean,
    val titulo: String,
    val corpo: String = "",
)

/** Corpo de `POST /tarefas/{id}/github-issue`: `corpo` vazio cria a issue sem corpo. */
@Serializable
data class CriarIssueGithubRequest(val titulo: String, val corpo: String)

/** Status da sugestão de issue do GitHub (`GithubSugestaoResponse.status`). */
@Serializable
enum class StatusGithubSugestao { PENDENTE, ACEITA, DESCARTADA }

/** Item da caixa de entrada (`GithubSugestaoResponse`); `projetoNome` é obrigatório no contrato. */
@Serializable
data class GithubSugestao(
    val id: String,
    val projetoId: String,
    val projetoNome: String,
    val githubRepo: String,
    val githubIssueNumero: Int,
    val githubIssueId: Long,
    val titulo: String,
    val corpo: String,
    val url: String,
    val status: StatusGithubSugestao,
    val createdAt: String,
    val updatedAt: String,
)

/** Corpo opcional de `POST …/sugestoes/{id}/aceitar`; omitido → MEDIA / 30 no backend. */
@Serializable
data class AceitarSugestaoRequest(
    val duracaoMinutos: Int? = null,
    val prioridade: Prioridade? = null,
)

/**
 * Filtros de `GET /tarefas` que o app usa. [status] padrão são os abertos.
 * [prazoDe]/[prazoAte] são instantes ISO-8601 UTC; o backend trata os dois limites como inclusivos.
 */
@Serializable
enum class AcaoTarefaLote {
    ALTERAR_PRAZO, ALTERAR_PROJETO, ADICIONAR_TAGS, REMOVER_TAGS, CONCLUIR, EXCLUIR, RESTAURAR
}

@Serializable
data class TarefaLoteFiltroRequest(
    val status: List<StatusTarefa>? = null,
    val somenteRaizes: Boolean? = null,
    val somenteDeletadas: Boolean? = null,
    val projetoId: String? = null,
)

@Serializable
data class AcoesTarefasLoteRequest(
    val acao: AcaoTarefaLote,
    val ids: List<String>? = null,
    val filtro: TarefaLoteFiltroRequest? = null,
    val prazo: String? = null,
    val semPrazo: Boolean? = null,
    val projetoId: String? = null,
    val semProjeto: Boolean? = null,
    val tagIds: List<String>? = null,
)

@Serializable
data class TarefaLoteItemResponse(val id: String, val titulo: String? = null)

@Serializable
data class TarefaLoteFalhaResponse(val id: String, val titulo: String? = null, val motivo: String)

@Serializable
data class PreviaExclusaoLoteRequest(
    val ids: List<String>? = null,
    val filtro: TarefaLoteFiltroRequest? = null,
)

@Serializable
data class PreviaExclusaoLoteResponse(val totalAfetadas: Int)

@Serializable
data class AcoesTarefasLoteResponse(
    val aplicadas: List<TarefaLoteItemResponse> = emptyList(),
    val falhas: List<TarefaLoteFalhaResponse> = emptyList(),
    val idsExcluidos: List<String> = emptyList(),
    val xpTotal: Int? = null,
)

data class FiltroTarefas(
    val somenteRaizes: Boolean = false,
    val parentId: String? = null,
    val projetoId: String? = null,
    val status: List<StatusTarefa> = STATUS_ABERTOS,
    val prazoDe: String? = null,
    val prazoAte: String? = null,
)

/** Metadados de paginação (`PageMetadata` do contrato): sempre presentes nas listagens. */
@Serializable
data class MetadadosPagina(
    val size: Int = 0,
    val number: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
) {
    val ultima: Boolean get() = number + 1 >= totalPages
}

@Serializable
data class PaginaTarefas(
    val content: List<Tarefa> = emptyList(),
    val page: MetadadosPagina = MetadadosPagina(),
) {
    val ultima: Boolean get() = page.ultima
    val totalElements: Long get() = page.totalElements
}

@Serializable
data class CriarTarefaRequest(
    val titulo: String,
    val duracaoMinutos: Int? = null,
    val prazo: String? = null,
    val projetoId: String? = null,
    val parentId: String? = null,
)

@Serializable
data class SessaoTarefaRequest(val duracaoMinutos: Int? = null, val data: String? = null)

// ---- Hábitos ----

@Serializable
data class SlotExecucaoHabito(
    val blocoId: String? = null,
    val execucaoId: String? = null,
    val status: StatusExecucao? = null,
    val iniciadoEm: String? = null,
)

@Serializable
enum class TipoHabito { TEMPO, METRICA }

@Serializable
enum class EstadoMetrica { VAZIO, PARCIAL, COMPLETO }

@Serializable
data class HabitoDoDia(
    val id: String,
    val titulo: String,
    // Servidor sem os campos de métrica (ou hábito TEMPO): tudo opcional, `TEMPO` por padrão.
    val tipo: TipoHabito = TipoHabito.TEMPO,
    val duracaoMinutos: Int = 0,
    val unidade: String? = null,
    val metaDiaria: Int? = null,
    val valor: Int? = null,
    val estado: EstadoMetrica? = null,
    val superou: Boolean? = null,
    val xpDoDia: Int? = null,
    val horarioPreferencial: String? = null,
    // Servidor anterior à H-02 não envia o campo: lista vazia.
    val lembretesMinutosAntes: List<Int> = emptyList(),
    val streakAtual: Int = 0,
    val cumprido: Boolean = false,
    val noPlanoAprovado: Boolean = false,
    val execucaoAvulsa: SlotExecucaoHabito? = null,
    val execucaoNoPlano: SlotExecucaoHabito? = null,
) {
    val emAndamento: SlotExecucaoHabito?
        get() = listOfNotNull(execucaoAvulsa, execucaoNoPlano).firstOrNull { it.status == StatusExecucao.EM_ANDAMENTO }

    val ehMetrica: Boolean get() = tipo == TipoHabito.METRICA
}

/** Resposta dos lançamentos do hábito por quantidade (`POST .../metrica/lancamentos`, `PUT .../metrica/dia`). */
@Serializable
data class MetricaDia(
    val habitoId: String,
    val data: String,
    val valor: Int = 0,
    val metaDia: Int = 1,
    val estado: EstadoMetrica = EstadoMetrica.VAZIO,
    val superou: Boolean = false,
    val xpDoDia: Int = 0,
    val xpAnterior: Int = 0,
    val streakAtual: Int = 0,
    val melhorStreak: Int = 0,
    val progresso: XpProgresso? = null,
)

@Serializable
data class LancarMetricaRequest(val delta: Int)

@Serializable
data class DefinirValorMetricaRequest(val valor: Int)

// ---- Páginas genéricas (Spring `Page`) ----

@Serializable
data class Pagina<T>(
    val content: List<T> = emptyList(),
    val page: MetadadosPagina = MetadadosPagina(),
) {
    val ultima: Boolean get() = page.ultima
}

// ---- Projetos ----

@Serializable
enum class StatusProjeto { ATIVO, ARQUIVADO }

@Serializable
data class Projeto(
    val id: String,
    val nome: String,
    val descricao: String? = null,
    val status: StatusProjeto = StatusProjeto.ATIVO,
    val ordem: Int = 0,
    val bloqueada: Boolean = false,
    /** Repo do GitHub ligado ao projeto (só leitura no app). */
    val githubRepoId: Long? = null,
    val githubRepo: String? = null,
    val githubCriarTarefaAuto: Boolean = false,
    val githubCriarIssueAuto: Boolean = false,
)

@Serializable
data class CriarProjetoRequest(val nome: String, val descricao: String? = null)

// ---- Decidir ----

@Serializable
data class ItemDecidir(
    val id: String,
    val titulo: String,
    val descricao: String? = null,
    val decidirAte: String? = null,
    val projetoId: String? = null,
    val tarefaId: String? = null,
) {
    val promovido: Boolean get() = tarefaId != null
}

@Serializable
data class CriarDecidirRequest(
    val titulo: String,
    val descricao: String? = null,
    val decidirAte: String? = null,
)

@Serializable
data class PromoverDecidirRequest(
    val prioridade: Prioridade? = null,
    val prazo: String? = null,
    val duracaoMinutos: Int? = null,
)

// ---- Capacidade ----

@Serializable
enum class DiaSemana { SEGUNDA, TERCA, QUARTA, QUINTA, SEXTA, SABADO, DOMINGO }

@Serializable
enum class OrigemCapacidade { OVERRIDE, SEMANAL, VAZIO }

@Serializable
data class CapacidadeSemanal(
    val id: String,
    val diaSemana: DiaSemana,
    val horas: Int,
    val ativo: Boolean,
)

@Serializable
data class CapacidadeResolvida(
    val data: String,
    val horas: Int?,
    val origem: OrigemCapacidade,
    val minutosOcupados: Int = 0,
    val minutosForaDasJanelas: Int = 0,
)

@Serializable
data class CriarCapacidadeSemanalItem(val diaSemana: DiaSemana, val horas: Int)

@Serializable
data class CriarCapacidadeSemanalRequest(val itens: List<CriarCapacidadeSemanalItem>)

@Serializable
data class AtualizarCapacidadeSemanalRequest(val horas: Int)
