package com.controlerotina.mobile.ui

data class AjudaContextualConteudo(
    val secao: String,
    val tituloTela: String,
    val resumo: String,
    val dicas: List<String>,
)

private val CONTEUDOS = listOf(
    AjudaContextualConteudo(
        secao = "tarefas",
        tituloTela = "Tarefas",
        resumo = "Liste e organize o que precisa ser planejado. Duração, prazo e prioridade alimentam o plano.",
        dicas = listOf(
            "Informe a duração para o bloco caber no dia.",
            "Use o prazo quando a entrega tiver data.",
            "O plano é gerado sob demanda a partir desta lista.",
        ),
    ),
    AjudaContextualConteudo(
        secao = "plano",
        tituloTela = "Hoje",
        resumo = "O plano sugere blocos para o dia. Você revisa e aprova; o sistema não impõe a agenda.",
        dicas = listOf(
            "Se algo não coube, ajuste capacidade, prazo ou prioridade.",
            "Aprove o plano antes de tratar os blocos como o dia combinado.",
            "Pausas do timer não entram no tempo de foco usado no XP.",
        ),
    ),
    AjudaContextualConteudo(
        secao = "habitos",
        tituloTela = "Hábitos",
        resumo = "Recorrências do dia a dia que disputam capacidade com as tarefas.",
        dicas = listOf(
            "Marque só os dias em que o hábito realmente acontece.",
            "Dê duração quando o hábito ocupa tempo no plano.",
            "Lembretes locais avisam no horário do hábito.",
        ),
    ),
    AjudaContextualConteudo(
        secao = "projetos",
        tituloTela = "Projetos",
        resumo = "Agrupe tarefas do mesmo esforço e acompanhe o andamento.",
        dicas = listOf(
            "Use projeto quando várias tarefas servem ao mesmo resultado.",
            "A reserva semanal, quando houver, protege tempo na capacidade.",
            "O detalhe mostra as tarefas abertas do projeto.",
        ),
    ),
    AjudaContextualConteudo(
        secao = "decidir",
        tituloTela = "Decidir",
        resumo = "Capture ideias ambíguas e decida depois: promover a tarefa ou descartar.",
        dicas = listOf(
            "Não planeje um item enquanto ele ainda estiver em Decidir.",
            "Ao promover, complete duração e prazo.",
            "Descarte o que perdeu sentido.",
        ),
    ),
    AjudaContextualConteudo(
        secao = "perfil",
        tituloTela = "Perfil",
        resumo = "Conta, lembretes, sugestões do GitHub e a central de ajuda.",
        dicas = listOf(
            "Tags, calendário e histórico continuam na versão web.",
            "Exportar dados gera um arquivo com o que você registrou.",
            "A exclusão da conta pede senha e a palavra EXCLUIR.",
        ),
    ),
    AjudaContextualConteudo(
        secao = "sugestoes",
        tituloTela = "Sugestões do GitHub",
        resumo = "Issues novas do GitHub aparecem aqui para você aceitar ou descartar.",
        dicas = listOf(
            "Sugestão não entra no plano enquanto não virar tarefa.",
            "Aceite só o que deve entrar na lista.",
            "Descartar tira o item da fila sem criar tarefa.",
        ),
    ),
)

private val POR_SECAO = CONTEUDOS.associateBy { it.secao }

fun ajudaContextualPorSecao(secao: String): AjudaContextualConteudo? = POR_SECAO[secao]

fun secoesAjudaMobile(): List<String> = CONTEUDOS.map { it.secao }

/** Telas empilhadas reusam a seção da aba ou do perfil correspondente. */
fun secaoAjudaDaAba(rotulo: String): String? = when (rotulo) {
    "Tarefas" -> "tarefas"
    "Hoje", "Plano" -> "plano"
    "Hábitos" -> "habitos"
    "Projetos" -> "projetos"
    "Decidir" -> "decidir"
    else -> null
}

fun secaoAjudaDaTelaEmpilhada(titulo: String): String? = when (titulo) {
    "Perfil" -> "perfil"
    "Lembretes" -> "habitos"
    "Sugestões do GitHub" -> "sugestoes"
    "Tarefa", "Subtarefa" -> "tarefas"
    "Projeto" -> "projetos"
    "Para decidir", "Decidido" -> "decidir"
    "Novo hábito", "Editar hábito" -> "habitos"
    else -> null
}
