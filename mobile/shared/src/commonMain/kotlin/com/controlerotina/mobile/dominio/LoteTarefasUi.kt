package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.Tarefa

const val PADDING_LISTA_TAREFAS = 96
const val PADDING_LISTA_TAREFAS_LOTE = 220

fun rotuloBotaoSelecao(modoSelecao: Boolean): String = if (modoSelecao) "Cancelar" else "Selecionar"

fun mostrarResultadoLote(falhas: Int, idsDesfazer: Int): Boolean =
    falhas > 0 || idsDesfazer > 0

fun paddingFundoLista(barraOuResultado: Boolean): Int =
    if (barraOuResultado) PADDING_LISTA_TAREFAS_LOTE else PADDING_LISTA_TAREFAS

fun expandidoDoCard(temFilhos: Boolean, aberto: Boolean?): Boolean? = if (temFilhos) aberto else null

fun quantidadeExclusaoLote(
    filtro: Boolean,
    visiveis: Int,
    selecionadas: List<Tarefa>,
    filhos: Map<String, List<Tarefa>>,
): Int = if (filtro) visiveis else contarAfetadasExclusaoLote(selecionadas, filhos)

fun tituloDialogoTags(adicionar: Boolean): String = if (adicionar) "Adicionar tag" else "Remover tag"
