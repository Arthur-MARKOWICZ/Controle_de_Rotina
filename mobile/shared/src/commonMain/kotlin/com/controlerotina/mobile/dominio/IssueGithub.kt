package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.Tarefa

private const val PREFIXO_GITHUB = "https://github.com/"

/** Link para a issue do GitHub vinculada à tarefa (spec `ui-tarefa-github`). */
data class LinkIssue(val url: String, val rotulo: String, val descricao: String)

/**
 * Devolve o link só para vínculo válido: número presente e URL `https://github.com/…`.
 * Defesa contra `javascript:`, `http:` ou outro host vindo da API.
 */
fun linkIssueGithub(tarefa: Tarefa): LinkIssue? {
    val url = tarefa.githubIssueUrl ?: return null
    val numero = tarefa.githubIssueNumero ?: return null
    if (!url.startsWith(PREFIXO_GITHUB) || numero < 1) return null
    val referencia = tarefa.githubRepo?.let { "$it#$numero" } ?: "#$numero"
    return LinkIssue(url = url, rotulo = "Issue #$numero", descricao = "Abrir issue $referencia no GitHub")
}
