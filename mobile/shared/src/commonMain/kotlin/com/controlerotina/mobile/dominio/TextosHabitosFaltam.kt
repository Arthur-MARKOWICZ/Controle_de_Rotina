package com.controlerotina.mobile.dominio

// Textos do cartão "Faltam hoje" e dos horários de hábitos, puros para testar na JVM.

const val ERRO_CARREGAR_HABITOS = "Não foi possível carregar os hábitos"
const val ROTULO_RECOLHER = "Recolher"

fun textoVerTodos(total: Int): String = "Ver todos (${(total - ITENS_FALTANTES_RECOLHIDO).coerceAtLeast(0)} a mais)"

fun textoIntervalo(pagina: PaginaFaltantes): String = "${pagina.inicio}–${pagina.fim} de ${pagina.total}"

fun avisoLimiteHorarios(): String = "Limite de $MAX_HORARIOS_HABITOS horários por dia"

const val AVISO_HORARIO_DUPLICADO = "Esse horário já existe"

fun textoContadorHorarios(qtd: Int): String =
    "$qtd de $MAX_HORARIOS_HABITOS horários" + if (qtd >= MAX_HORARIOS_HABITOS) ". ${avisoLimiteHorarios()}" else ""

/** Aviso após tentar adicionar; `null` quando adicionou. */
fun avisoDaAdicao(r: ResultadoAdicao): String? = when (r) {
    ResultadoAdicao.Duplicado -> AVISO_HORARIO_DUPLICADO
    ResultadoAdicao.LimiteAtingido -> avisoLimiteHorarios()
    is ResultadoAdicao.Adicionado -> null
}
