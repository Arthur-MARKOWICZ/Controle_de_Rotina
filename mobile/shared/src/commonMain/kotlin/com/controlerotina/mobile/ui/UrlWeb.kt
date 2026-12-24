package com.controlerotina.mobile.ui

private val ORIGEM = Regex("^(https?://[^/?#\\s]+)", RegexOption.IGNORE_CASE)

/** Origem do site: [webBaseUrl] quando definida; senão a origem da API. */
internal fun origemWeb(baseUrlApi: String, webBaseUrl: String = ""): String {
    val base = webBaseUrl.ifBlank { baseUrlApi }.trim()
    return ORIGEM.find(base)?.groupValues?.get(1) ?: base.trimEnd('/')
}

/**
 * Link da tela web "Esqueci a senha". Usa [webBaseUrl] quando definida (WEB_BASE_URL); senão a origem da API,
 * porque em produção o Nginx serve web e API no mesmo domínio.
 */
fun urlEsqueciSenha(baseUrlApi: String, webBaseUrl: String = ""): String =
    "${origemWeb(baseUrlApi, webBaseUrl)}/esqueci-senha"

/**
 * Central de ajuda web. Sem [secao], aponta para `/ajuda`; com seção, para `/ajuda#<secao>`.
 * Seção em branco equivale a omitir o fragmento.
 */
fun urlAjuda(baseUrlApi: String, webBaseUrl: String = "", secao: String? = null): String {
    val base = "${origemWeb(baseUrlApi, webBaseUrl)}/ajuda"
    val ancora = secao?.trim()?.removePrefix("#").orEmpty()
    return if (ancora.isEmpty()) base else "$base#$ancora"
}
