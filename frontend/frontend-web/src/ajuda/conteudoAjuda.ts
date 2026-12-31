export const AJUDA_SECAO_IDS = [
  'primeiros-passos',
  'tarefas',
  'decidir',
  'projetos',
  'objetivos',
  'plano',
  'habitos',
  'capacidade',
  'calendario',
  'historico',
  'revisao',
  'tags',
  'sugestoes',
  'perfil',
  'integracoes',
  'atalhos',
] as const

export type AjudaSecaoId = (typeof AJUDA_SECAO_IDS)[number]

export type AjudaSubtopico = {
  id: string
  titulo: string
  texto: string
}

export type AjudaSecao = {
  id: AjudaSecaoId
  titulo: string
  palavrasChave: string[]
  oQueE: string
  comoUsar: string[]
  atencao?: string
  contextual: {
    tituloTela: string
    resumo: string
    dicas: string[]
  }
  subtopicos?: AjudaSubtopico[]
}

export const SECOES_AJUDA: AjudaSecao[] = [
  {
    id: 'primeiros-passos',
    titulo: 'Primeiros passos',
    palavrasChave: ['começar', 'onboarding', 'ativar', 'primeiro plano'],
    oQueE:
      'O Rotina monta um plano executável a partir do que você precisa fazer, do tempo estimado e do prazo. O momento de ativação é gerar e aprovar o primeiro plano com base na capacidade real.',
    comoUsar: [
      'Cadastre a primeira tarefa com duração e, se houver, prazo.',
      'Confira a capacidade semanal: contas novas nascem com segunda a sexta, 4 horas por dia.',
      'Gere o plano, revise os blocos e aprove só o que fizer sentido.',
      'Execute o bloco com o timer e acompanhe o progresso no histórico.',
    ],
    atencao:
      'O sistema sugere; você revisa e aprova. Nada entra no dia sem essa confirmação.',
    contextual: {
      tituloTela: 'Primeiros passos',
      resumo:
        'Comece pelas tarefas, ajuste a capacidade e gere o primeiro plano. O plano é uma sugestão sob demanda.',
      dicas: [
        'Crie pelo menos uma tarefa com duração realista.',
        'Ajuste as horas disponíveis da semana antes de gerar o plano.',
        'Aprove o plano só depois de revisar os blocos.',
      ],
    },
  },
  {
    id: 'tarefas',
    titulo: 'Tarefas',
    palavrasChave: ['lista', 'prazo', 'duração', 'prioridade', 'subtarefa', 'recorrência'],
    oQueE:
      'Tarefas é a casa do app: o que precisa ser planejado, com duração, prazo, prioridade, tags, subtarefas e recorrência.',
    comoUsar: [
      'Crie rápido só com o título e complete duração e prazo quando souber.',
      'Use prioridade e prazo para o motor decidir o que entra primeiro.',
      'Quebre trabalho grande em subtarefas sem perder o vínculo com a tarefa-mãe.',
      'Filtre e ordene a lista antes de pedir o plano do dia.',
    ],
    atencao:
      'Sem duração, o plano não consegue reservar tempo. Estimativas melhores deixam o dia mais honesto.',
    contextual: {
      tituloTela: 'Tarefas',
      resumo:
        'Liste, filtre e ordene o que precisa ser planejado. Duração, prazo e prioridade alimentam o plano.',
      dicas: [
        'Informe a duração em minutos para o bloco caber no dia.',
        'Use o prazo quando a entrega tiver data.',
        'Abra o plano quando a lista já estiver pronta para organizar.',
      ],
    },
  },
  {
    id: 'decidir',
    titulo: 'Decidir',
    palavrasChave: ['ideia', 'ambíguo', 'promover', 'descartar', 'inbox'],
    oQueE:
      'Decidir guarda ideias ainda ambíguas. Depois você promove o item a tarefa ou descarta, sem misturar com o que já está pronto para planejar.',
    comoUsar: [
      'Capture a ideia sem exigir duração ou prazo na hora.',
      'Revise a lista quando tiver um minuto e decida o destino de cada item.',
      'Promova só o que virou compromisso com tempo estimado.',
      'Descarte o que não vai acontecer, para a lista não virar ruído.',
    ],
    contextual: {
      tituloTela: 'Decidir',
      resumo:
        'Capture ideias ambíguas e decida depois: promover a tarefa ou descartar.',
      dicas: [
        'Não planeje um item enquanto ele ainda estiver em Decidir.',
        'Ao promover, complete duração e prazo.',
        'Descarte o que perdeu sentido.',
      ],
    },
  },
  {
    id: 'projetos',
    titulo: 'Projetos',
    palavrasChave: ['reserva', 'esforço', 'hub', 'github', 'repositório'],
    oQueE:
      'Projetos agrupam tarefas do mesmo esforço e podem reservar tempo na capacidade semanal.',
    comoUsar: [
      'Crie o projeto e vincule as tarefas que pertencem a ele.',
      'Reserve horas na semana quando o esforço precisa de espaço garantido.',
      'Abra o hub do projeto para ver o andamento e as tarefas abertas.',
      'Se usar GitHub, ligue o repositório no próprio projeto.',
    ],
    atencao:
      'A reserva ocupa capacidade. Se reservar demais, o plano avisa o que não coube.',
    contextual: {
      tituloTela: 'Projetos',
      resumo:
        'Agrupe tarefas do mesmo esforço e reserve tempo na capacidade.',
      dicas: [
        'Use projeto quando várias tarefas servem ao mesmo resultado.',
        'A reserva semanal protege tempo para esse esforço.',
        'No hub, acompanhe as tarefas abertas do projeto.',
      ],
    },
  },
  {
    id: 'objetivos',
    titulo: 'Metas',
    palavrasChave: ['meta', 'objetivo', 'progresso', 'prazo', 'vínculo', 'início', 'ano', 'alvo', 'lançamento', 'planejar o ano'],
    oQueE:
      'Metas são o que você quer alcançar e manter à vista. Dá para ligar tarefas, projetos e hábitos e acompanhar o progresso, ou medir por um alvo em quantidade, como 12 livros.',
    comoUsar: [
      'Escreva o resultado desejado e, se quiser, defina início e prazo. Antes do início, a meta mostra "Começa em" e não conta progresso.',
      'Para medir em quantidade, informe o alvo e escolha "Lançar à mão" (com a unidade, no detalhe dá para corrigir e remover) ou "Somar de um hábito" por quantidade, que soma desde o início da meta. Atingir o alvo não conclui a meta.',
      'Com alvo, início e prazo, a meta diz o esperado até hoje e se está "No ritmo" ou "Atrasada". Sem alvo, vincule os itens que a movem: o percentual mostra o cumprido até hoje, não o total.',
      'Use o filtro por ano para ver as metas de um período, ou "Sem data" para as que não têm início nem prazo. Arquive ou conclua quando a meta deixar de orientar a semana.',
      'Em "Planejar o ano", monte as metas em três passos (nomes, período e hábito da semana) e crie todas de uma vez: se uma falhar, nenhuma é criada. Dá para criar já no primeiro passo.',
    ],
    contextual: {
      tituloTela: 'Metas',
      resumo: 'O que você quer alcançar. Mantenha à vista e ligue o trabalho que leva até lá.',
      dicas: [
        'Uma meta sem itens vinculados não mostra progresso real.',
        'O detalhe concentra prazo, status e vínculos.',
        'Revise metas na revisão da semana.',
      ],
    },
  },
  {
    id: 'plano',
    titulo: 'Plano',
    palavrasChave: ['dia', 'bloco', 'aprovar', 'gerar', 'conflito', 'timer', 'pomodoro'],
    oQueE:
      'O plano do dia é o produto: o motor cruza capacidade, prazos e prioridade e sugere blocos. Você revisa, ajusta e aprova.',
    comoUsar: [
      'Gere o plano quando tarefas e capacidade já estiverem razoáveis.',
      'Leia o motivo abaixo de cada bloco e os avisos de conflito, que mostram o que não coube até o prazo.',
      'Aprove o rascunho só depois de revisar os blocos.',
      'Execute com o timer; no Pomodoro, a pausa congela o tempo de foco.',
      'No modo foco, aberto pela barra do timer, ficam só o bloco, o tempo e as subtarefas; sair não interrompe a sessão.',
    ],
    atencao:
      'Capacidade limita o plano. XP e calibração usam só o tempo de foco: pausas não entram nos minutos efetivos.',
    contextual: {
      tituloTela: 'Plano',
      resumo:
        'O plano sugere blocos para o dia. Você revisa e aprova; o sistema não impõe a agenda.',
      dicas: [
        'Se algo não coube, ajuste capacidade, prazo ou prioridade.',
        'Aprove o plano antes de tratar os blocos como o dia combinado.',
        'O timer registra o foco; a pausa do Pomodoro não conta como execução.',
      ],
    },
  },
  {
    id: 'habitos',
    titulo: 'Hábitos',
    palavrasChave: ['recorrência', 'sequência', 'métrica', 'histórico', 'lembrete'],
    oQueE:
      'Hábitos são recorrências leves do dia a dia. Eles disputam capacidade com as tarefas e podem ter dias da semana, duração ou métrica.',
    comoUsar: [
      'Marque só os dias em que o hábito realmente acontece.',
      'Dê duração quando o hábito ocupa tempo no plano.',
      'Use o histórico para ver as últimas duas semanas, do que pede atenção ao que está em dia.',
      'No Android, lembretes locais avisam no horário do hábito.',
    ],
    atencao:
      'Hábito com duração entra na conta do dia. Sem duração, ele não reserva bloco como uma tarefa.',
    contextual: {
      tituloTela: 'Hábitos',
      resumo:
        'Recorrências do dia a dia que disputam capacidade com as tarefas.',
      dicas: [
        'Escolha os dias da semana com honestidade.',
        'A página do hábito mostra sequência e panorama.',
        'O histórico destaca o que mais precisa de atenção.',
      ],
    },
  },
  {
    id: 'capacidade',
    titulo: 'Capacidade',
    palavrasChave: ['horas', 'janela', 'exceção', 'disponível', 'google'],
    oQueE:
      'Capacidade diz quantas horas você tem em cada dia da semana, com exceções por data e janelas de horário.',
    comoUsar: [
      'Ajuste as horas de cada dia para a semana real, não a ideal.',
      'Use exceção quando um dia específico for diferente.',
      'Defina janelas se o trabalho só cabe em certos horários.',
      'Se o Google Calendar estiver ligado, compromissos ocupados podem descontar da capacidade.',
    ],
    atencao:
      'Capacidade não é o plano. Ela só limita o que o plano consegue encaixar. Contas novas começam com segunda a sexta, 4 horas.',
    contextual: {
      tituloTela: 'Capacidade',
      resumo:
        'Defina quantas horas você tem em cada dia. O plano usa esse teto para encaixar blocos.',
      dicas: [
        'Capacidade limita o plano; ela não agenda as tarefas sozinha.',
        'Exceções por data cobrem feriado, viagem ou plantão.',
        'Janelas de horário evitam bloco fora do período útil.',
      ],
    },
  },
  {
    id: 'calendario',
    titulo: 'Calendário',
    palavrasChave: ['mês', 'semana', 'prazo', 'plano aprovado'],
    oQueE:
      'O calendário mostra o plano aprovado e os prazos no horizonte, para ver a semana sem abrir cada dia.',
    comoUsar: [
      'Alterne a visão do período para achar buracos e prazos próximos.',
      'Trate o calendário como consulta: o plano continua sendo gerado e aprovado em Plano.',
      'Prazos de tarefas aparecem mesmo quando o bloco ainda não foi aprovado.',
    ],
    contextual: {
      tituloTela: 'Calendário',
      resumo: 'Plano aprovado e prazos no horizonte.',
      dicas: [
        'Use o calendário para enxergar a semana, não para montar o plano.',
        'Só o plano aprovado aparece como compromisso do dia.',
        'Prazos ajudam a ver o que vence no período.',
      ],
    },
  },
  {
    id: 'historico',
    titulo: 'Histórico',
    palavrasChave: ['progresso', 'xp', 'semana', 'calibração', 'marcos', 'semana cumprida'],
    oQueE:
      'O histórico mostra o progresso do dia e da semana: o que foi executado, o XP e a calibração das estimativas.',
    comoUsar: [
      'Olhe o dia para conferir o que realmente foi feito.',
      'Use a semana para ver ritmo, não só um dia isolado.',
      'A calibração compara o tempo estimado com o tempo real de foco.',
      'Em Marcos, veja as semanas cumpridas e as horas alcançadas em cada meta. Semana cumprida é a que terminou com ao menos 80% dos minutos do plano aprovado concluídos, com plano em pelo menos 3 dias.',
    ],
    atencao:
      'O tempo real usado no XP e na calibração desconta pausas. Conclusão direta sem timer segue a regra própria da tarefa.',
    contextual: {
      tituloTela: 'Histórico',
      resumo: 'Progresso do dia e da semana, com o que foi executado.',
      dicas: [
        'Compare estimado e realizado para calibrar as próximas durações.',
        'Pausas do timer não entram no tempo de foco.',
        'O histórico não substitui a revisão da semana.',
      ],
    },
  },
  {
    id: 'revisao',
    titulo: 'Revisão da semana',
    palavrasChave: ['fechar', 'próxima', 'semanal'],
    oQueE:
      'A revisão é uns minutos para fechar a semana e sair com o plano da próxima: tarefas, decisões e o que ficou para trás.',
    comoUsar: [
      'Abra a revisão no fim da semana, antes de gerar o próximo plano.',
      'Trate pendências: remarcar, concluir ou soltar o que não vai acontecer.',
      'Saia com a capacidade e a lista prontas para a semana seguinte.',
    ],
    contextual: {
      tituloTela: 'Revisão da semana',
      resumo:
        'Uns minutos para fechar a semana e sair com o plano da próxima.',
      dicas: [
        'Não gere a próxima semana em cima de uma lista desatualizada.',
        'Decida o destino do que atrasou.',
        'A revisão não aprova o plano sozinha.',
      ],
    },
  },
  {
    id: 'tags',
    titulo: 'Tags',
    palavrasChave: ['rótulo', 'cor', 'filtro'],
    oQueE:
      'Tags organizam tarefas, hábitos e projetos com rótulos coloridos, para filtrar sem mudar o planejamento.',
    comoUsar: [
      'Crie poucas tags estáveis, como contexto ou área.',
      'Aplique a tag no item; o plano não depende da cor.',
      'Use o filtro da lista de tarefas quando a semana misturar assuntos.',
    ],
    contextual: {
      tituloTela: 'Tags',
      resumo: 'Organize tarefas, hábitos e projetos com rótulos coloridos.',
      dicas: [
        'Prefira poucas tags que você realmente filtra.',
        'A cor ajuda a reconhecer; o nome é o que vale.',
        'Apagar uma tag não apaga as tarefas.',
      ],
    },
  },
  {
    id: 'sugestoes',
    titulo: 'Sugestões',
    palavrasChave: ['github', 'issue', 'aceitar', 'descartar'],
    oQueE:
      'Sugestões reúne issues novas do GitHub para você aceitar como tarefa ou descartar. Nada vira tarefa sem essa decisão, salvo a sincronização que você mesmo ligou no projeto.',
    comoUsar: [
      'Conecte o GitHub em Integrações e ligue o repositório no projeto.',
      'Abra Sugestões quando houver pendências e leia o título antes de aceitar.',
      'Aceite só o que deve entrar na lista de tarefas.',
      'Descarte o que não é seu ou não cabe agora.',
    ],
    atencao:
      'Issues do dono ou de colaboradores podem virar tarefa automaticamente se o switch do projeto estiver ligado. As demais ficam como sugestão.',
    contextual: {
      tituloTela: 'Sugestões',
      resumo:
        'Issues novas do GitHub aparecem aqui para você aceitar ou descartar.',
      dicas: [
        'Sugestão não entra no plano enquanto não virar tarefa.',
        'Confira o projeto ligado ao repositório.',
        'Descartar tira o item da fila sem criar tarefa.',
      ],
    },
  },
  {
    id: 'perfil',
    titulo: 'Perfil',
    palavrasChave: ['conta', 'senha', 'tema', 'xp', 'dados', 'lgpd', 'exportar'],
    oQueE:
      'O perfil concentra conta, segurança, aparência, progresso de XP e os seus dados (exportar ou excluir).',
    comoUsar: [
      'Atualize nome e e-mail em Conta, confirmando com a senha atual.',
      'Troque a senha em Segurança.',
      'Escolha tema claro, escuro ou do sistema em Aparência.',
      'Exporte os dados antes de excluir a conta; a exclusão pede senha e a palavra EXCLUIR.',
    ],
    atencao:
      'XP é feedback leve de progresso, não o núcleo do produto. Pausas do timer não entram no tempo de foco usado no XP.',
    contextual: {
      tituloTela: 'Perfil',
      resumo: 'Escolha o que quer ver ou ajustar: conta, senha, tema, XP e seus dados.',
      dicas: [
        'Mudanças de conta pedem a senha atual.',
        'O nível de XP sobe com o progresso registrado.',
        'Exportar gera um arquivo com o que você registrou.',
      ],
    },
  },
  {
    id: 'integracoes',
    titulo: 'Integrações',
    palavrasChave: ['github', 'google', 'slack', 'notion', 'ical', 'mcp', 'calendar'],
    oQueE:
      'Integrações ligam o Rotina a serviços externos. Todas são opcionais e podem ser desconectadas.',
    comoUsar: [
      'Conecte só o que você já usa na semana.',
      'Revise o que cada serviço lê ou envia antes de autorizar.',
      'Desconecte quando não precisar mais; o planejamento continua no Rotina.',
    ],
    atencao:
      'O Google Calendar pode espelhar prazos e descontar compromissos ocupados da capacidade. O feed iCal é somente leitura.',
    contextual: {
      tituloTela: 'Integrações',
      resumo: 'Conecte o app a outros serviços, sempre de forma opcional.',
      dicas: [
        'Cada serviço tem sua própria tela de conexão.',
        'Nada é ligado sem a sua autorização.',
        'O guia completo descreve GitHub, Google, Slack, Notion, iCal e MCP.',
      ],
    },
    subtopicos: [
      {
        id: 'github',
        titulo: 'GitHub',
        texto:
          'Ligue o GitHub App, escolha repositórios e, no projeto, o repositório correspondente. Issues podem virar sugestão ou tarefa, conforme os switches do projeto.',
      },
      {
        id: 'google',
        titulo: 'Google',
        texto:
          'O Google Calendar pode mostrar prazos na agenda e descontar horários ocupados da capacidade dos próximos dias. A leitura é opcional e pode ser desligada.',
      },
      {
        id: 'slack',
        titulo: 'Slack',
        texto:
          'O Slack envia um resumo diário no horário combinado. Os títulos das tarefas do resumo vão para o canal que você escolher.',
      },
      {
        id: 'notion',
        titulo: 'Notion',
        texto:
          'A importação do Notion é pontual: lê título, prazo, estimativa e conclusão da base. O token fica cifrado e some ao desconectar.',
      },
      {
        id: 'ical',
        titulo: 'iCal',
        texto:
          'O feed iCal é somente leitura, para ver plano e prazos em outro calendário. Quem tiver o link consegue ler o feed; gere outro se ele vazar.',
      },
      {
        id: 'mcp',
        titulo: 'MCP',
        texto:
          'O servidor MCP conecta Cursor, Claude Code ou Claude Desktop à sua rotina. A autorização usa o código mostrado no terminal e pode ser revogada.',
      },
    ],
  },
  {
    id: 'atalhos',
    titulo: 'Atalhos',
    palavrasChave: ['teclado', 'n', 'g h', 'interrogação'],
    oQueE:
      'No web logado, atalhos de teclado aceleram a navegação. Eles são ignorados quando o foco está em um campo de texto.',
    comoUsar: [
      'N abre nova tarefa (inline em Tarefas; quick add nas demais telas).',
      'G e depois H, T, P, O, C ou I vai para Plano, Tarefas, Projetos, Metas, Capacidade ou Histórico.',
      '? abre a lista de atalhos. A ajuda da tela fica no ícone ao lado do título.',
      'Ctrl+A (Cmd+A no Mac) seleciona as tarefas visíveis da página. Esc limpa a seleção.',
    ],
    atencao:
      'A tecla ? continua exclusiva do diálogo de atalhos. Ela não abre a ajuda contextual da tela.',
    contextual: {
      tituloTela: 'Atalhos',
      resumo: 'Atalhos de teclado do web: N para nova tarefa, G seguido da letra para navegar, ? para esta lista.',
      dicas: [
        'Os atalhos não disparam enquanto você digita.',
        'G H vai para o Plano; G T volta para Tarefas.',
        'A central de ajuda completa está em /ajuda.',
      ],
    },
  },
]

const POR_ID = new Map(SECOES_AJUDA.map((secao) => [secao.id, secao]))

export function secaoAjudaPorId(id: string): AjudaSecao | undefined {
  return POR_ID.get(id as AjudaSecaoId)
}

export function ehAjudaSecaoId(id: string): id is AjudaSecaoId {
  return POR_ID.has(id as AjudaSecaoId)
}

function normalizar(texto: string): string {
  return texto
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .trim()
}

function textoDaSecao(secao: AjudaSecao): string {
  return [secao.titulo, ...secao.palavrasChave, ...(secao.subtopicos?.map((sub) => sub.titulo) ?? [])].join(
    ' ',
  )
}

/** Filtra seções por título ou palavras-chave. Consulta vazia devolve a lista completa. */
export function filtrarSecoesAjuda(consulta: string, secoes: AjudaSecao[] = SECOES_AJUDA): AjudaSecao[] {
  const termo = normalizar(consulta)
  if (!termo) {
    return secoes
  }
  return secoes.filter((secao) => normalizar(textoDaSecao(secao)).includes(termo))
}
