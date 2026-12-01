package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.Projeto
import com.controlerotina.mobile.api.StatusProjeto
import com.controlerotina.mobile.api.Tarefa

private const val PREFIXO_GITHUB = "https://github.com/"

/** Link para a issue do GitHub vinculada à tarefa (spec `ui-tarefa-github`). */
data class LinkIssue(val url: String, val rotulo: String, val descricao: String)

/**
 * Devolve o link só para URL `https://github.com/…` e número ≥ 1.
 * Defesa contra `javascript:`, `http:` ou outro host vindo da API.
 */
fun linkIssueGithub(url: String, numero: Int, repo: String?): LinkIssue? {
    if (!url.startsWith(PREFIXO_GITHUB) || numero < 1) return null
    val referencia = repo?.let { "$it#$numero" } ?: "#$numero"
    return LinkIssue(url = url, rotulo = "Issue #$numero", descricao = "Abrir issue $referencia no GitHub")
}

/** Link da issue vinculada à tarefa, se o vínculo for seguro. */
fun linkIssueGithub(tarefa: Tarefa): LinkIssue? {
    val url = tarefa.githubIssueUrl ?: return null
    val numero = tarefa.githubIssueNumero ?: return null
    return linkIssueGithub(url, numero, tarefa.githubRepo)
}

/**
 * Botão "Criar issue no GitHub": tarefa não apagada e sem issue, num projeto ativo com repo ligado.
 * [projeto] é o projeto salvo da tarefa (procurado entre os ativos), ou `null`.
 */
fun podeCriarIssueGithub(tarefa: Tarefa, projeto: Projeto?): Boolean =
    !tarefa.deletada &&
        tarefa.githubIssueNumero == null &&
        tarefa.githubRepo == null &&
        projeto != null &&
        projeto.id == tarefa.projetoId &&
        projeto.status == StatusProjeto.ATIVO &&
        !projeto.githubRepo.isNullOrBlank()

const val TITULO_PERMISSAO_GITHUB = "Permissão do GitHub ausente"

/** Mensagem do erro da prévia ou da criação (spec `ui-tarefa-github-issue-criacao`). `null` = falha de rede. */
fun mensagemErroIssueGithub(status: Int?, title: String?): String = when {
    status == 409 -> "Esta tarefa já tem uma issue."
    status == 422 -> "O projeto desta tarefa não tem repositório do GitHub."
    status == 502 && title == TITULO_PERMISSAO_GITHUB ->
        "O App do GitHub ainda não tem a permissão Issues. Aceite a atualização do App no GitHub e tente de novo."
    status == 503 -> "A integração com o GitHub não está disponível agora."
    else -> "Não foi possível falar com o GitHub. Tente novamente."
}
