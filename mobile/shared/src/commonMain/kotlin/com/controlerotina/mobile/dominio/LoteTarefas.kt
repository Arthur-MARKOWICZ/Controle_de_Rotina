package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.AcaoTarefaLote
import com.controlerotina.mobile.api.AcoesTarefasLoteRequest
import com.controlerotina.mobile.api.Tarefa

/** Texto da barra de seleção em lote. */
fun rotuloSelecaoLote(quantidade: Int, filtro: Boolean): String = when {
    filtro -> "Todas do filtro"
    quantidade == 1 -> "1 selecionada"
    else -> "$quantidade selecionadas"
}

fun quantidadeSelecaoLote(selecionadas: Int, visiveis: Int, filtro: Boolean): Int =
    if (filtro) visiveis else selecionadas

fun podeAplicarLote(selecionadas: Int, filtro: Boolean, ocupado: Boolean): Boolean =
    !ocupado && (filtro || selecionadas > 0)

fun idsParaDesfazer(acaoExclusao: Boolean, idsExcluidos: List<String>): List<String> =
    if (acaoExclusao) idsExcluidos else emptyList()

fun mensagemFalhaLote(titulo: String?, id: String, motivo: String): String =
    "${titulo ?: id}: $motivo"

fun tarefaSelecionadaNoLote(id: String, selecionadas: Set<String>, filtro: Boolean): Boolean =
    filtro || id in selecionadas

fun mostrarBarraLote(modoSelecao: Boolean, selecionadas: Int, filtro: Boolean): Boolean =
    modoSelecao && (filtro || selecionadas > 0)

fun textoConfirmacaoExclusao(quantidade: Int, filtro: Boolean): String {
    val contagem = if (quantidade == 1) "1 tarefa será excluída." else "$quantidade tarefas serão excluídas."
    return if (filtro) "Todas do filtro: $contagem" else contagem
}

fun pedidoPrazoLote(iso: String?): AcoesTarefasLoteRequest? {
    val prazo = iso?.trim().orEmpty()
    if (prazo.isEmpty()) return null
    return AcoesTarefasLoteRequest(AcaoTarefaLote.ALTERAR_PRAZO, prazo = prazo)
}

fun idsVisiveisLote(
    tarefas: List<Tarefa>,
    filhos: Map<String, List<Tarefa>>,
    expandidos: Set<String>,
): List<String> {
    val ids = mutableListOf<String>()
    for (tarefa in tarefas) {
        ids += tarefa.id
        if (tarefa.id in expandidos) {
            ids += filhos[tarefa.id].orEmpty().map { it.id }
        }
    }
    return ids
}

fun contarAfetadasExclusaoLote(
    selecionadas: List<Tarefa>,
    filhos: Map<String, List<Tarefa>>,
): Int {
    val ids = selecionadas.mapTo(mutableSetOf()) { it.id }
    for (tarefa in selecionadas) {
        if (!tarefa.temFilhos) continue
        for (filho in filhos[tarefa.id].orEmpty()) {
            ids.add(filho.id)
        }
    }
    return ids.size
}
