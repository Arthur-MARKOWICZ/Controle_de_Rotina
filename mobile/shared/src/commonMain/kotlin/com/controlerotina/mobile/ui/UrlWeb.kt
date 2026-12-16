package com.controlerotina.mobile.ui

private val ORIGEM = Regex("^(https?://[^/?#\\s]+)", RegexOption.IGNORE_CASE)

/**
 * Link da tela web "Esqueci a senha". Usa [webBaseUrl] quando definida (WEB_BASE_URL); senão a origem da API,
 * porque em produção o Nginx serve web e API no mesmo domínio.
 */
fun urlEsqueciSenha(baseUrlApi: String, webBaseUrl: String = ""): String {
    val base = webBaseUrl.ifBlank { baseUrlApi }.trim()
    val origem = ORIGEM.find(base)?.groupValues?.get(1) ?: base.trimEnd('/')
    return "$origem/esqueci-senha"
}
