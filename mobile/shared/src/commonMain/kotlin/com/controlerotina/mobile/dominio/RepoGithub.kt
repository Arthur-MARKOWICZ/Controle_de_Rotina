package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.Projeto

/** Rótulo do repo do GitHub ligado ao projeto (spec `ui-projeto-github`); `null` quando não há. */
fun rotuloRepoGithub(projeto: Projeto): String? = projeto.githubRepo?.trim()?.takeIf { it.isNotEmpty() }
