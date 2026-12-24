# Spec Delta

## Purpose

Oferece uma central de ajuda pública no web e ajuda contextual nas telas logadas, para o usuário entender cada superfície do Rotina e o fluxo de planejamento.

## ADDED Requirements

### Requirement: Página pública de ajuda
O web MUST servir `/ajuda` sem exigir login, fora do redirecionamento catch-all, com título da aba "Ajuda — Rotina". A página MUST listar as seções primeiros-passos, tarefas, decidir, projetos, objetivos, plano, habitos, capacidade, calendario, historico, revisao, tags, sugestoes, perfil, integracoes (GitHub, Google, Slack, Notion, iCal, MCP) e atalhos.

#### Scenario: Visitante abre a ajuda
- **WHEN** alguém acessa `/ajuda` sem sessão
- **THEN** a página mostra o título Ajuda, as seções obrigatórias e o link Entrar para `/login`

#### Scenario: Usuário logado abre a ajuda
- **WHEN** alguém autenticado acessa `/ajuda`
- **THEN** a página aparece fora do shell do app e o link de saída é Voltar ao app para `/tarefas`

#### Scenario: Âncora de seção
- **WHEN** a URL é `/ajuda#capacidade`
- **THEN** a seção Capacidade fica visível e o foco vai para o título dessa seção

#### Scenario: Rota desconhecida continua no catch-all
- **WHEN** alguém acessa `/ajuda/extra`
- **THEN** o app não trata o caminho como a página de ajuda

### Requirement: Índice, filtro e layout da ajuda
Em viewport de pelo menos 900px a ajuda MUST mostrar índice lateral e conteúdo em duas colunas. Abaixo de 900px o índice MUST ficar num bloco recolhível "Ir para uma seção". Um campo MUST filtrar seções por título ou palavras-chave no cliente e MUST oferecer estado vazio com "Limpar filtro".

#### Scenario: Filtro encontra seção
- **WHEN** o usuário filtra por "capacidade"
- **THEN** só as seções correspondentes permanecem visíveis

#### Scenario: Filtro sem resultado
- **WHEN** o filtro não casa com nenhuma seção
- **THEN** aparece o estado vazio e Limpar filtro restaura a lista completa

#### Scenario: Índice mobile
- **WHEN** a viewport é menor que 900px
- **THEN** o índice aparece recolhido em "Ir para uma seção"

### Requirement: Conteúdo fiel ao produto
Cada seção da ajuda MUST ter "O que é", "Como usar melhor" e, quando houver regra importante, "Dica / Atenção". Os textos MUST refletir o produto atual: o plano é sugestão aprovada pelo usuário; capacidade limita o plano; XP considera o tempo de foco.

#### Scenario: Capacidade versus plano
- **WHEN** o usuário lê a seção Capacidade
- **THEN** o texto explica que a capacidade limita o que o plano consegue encaixar

#### Scenario: XP e tempo de foco
- **WHEN** o usuário lê a seção de perfil ou plano sobre XP
- **THEN** o texto diz que pausas não entram no tempo de foco usado no XP

### Requirement: Pontos de entrada no web
O web MUST oferecer o link Ajuda no grupo Consulta da sidebar, no menu da conta acima de Sair, no menu Mais abaixo de Perfil, nos rodapés de autenticação e das páginas legais, e o link "Ver guia de primeiros passos" no checklist de onboarding para `/ajuda#primeiros-passos`.

#### Scenario: Sidebar logada
- **WHEN** o usuário autenticado vê a sidebar em desktop
- **THEN** Ajuda aparece no final do grupo Consulta

#### Scenario: Menu Mais no mobile
- **WHEN** o usuário abre Mais
- **THEN** Ajuda aparece abaixo de Perfil

#### Scenario: Rodapé deslogado
- **WHEN** o visitante vê login ou uma página legal
- **THEN** o rodapé inclui Ajuda, Privacidade e Termos de uso

#### Scenario: Onboarding
- **WHEN** o checklist de primeiros passos está visível
- **THEN** o link Ver guia de primeiros passos aponta para `/ajuda#primeiros-passos`

### Requirement: Ajuda contextual nas telas logadas
Cada tela logada com cabeçalho de página MUST mostrar um gatilho de ajuda ao lado do título, com nome acessível "Ajuda sobre" seguido do título da tela. O painel MUST trazer resumo, dicas e o link "Ver guia completo" para a âncora correspondente. Drawers e formulários MUST NOT ganhar botões de ajuda por campo. A tecla `?` MUST continuar abrindo só o diálogo de atalhos.

#### Scenario: Abrir ajuda da tela
- **WHEN** o usuário aciona o gatilho em Tarefas no desktop
- **THEN** abre um diálogo com o resumo de Tarefas e o link Ver guia completo para `/ajuda#tarefas`

#### Scenario: Mobile usa sheet
- **WHEN** a viewport é menor que 640px e o usuário abre a ajuda contextual
- **THEN** o conteúdo aparece num sheet com botão Fechar

#### Scenario: Escape devolve o foco
- **WHEN** o painel de ajuda contextual está aberto e o usuário pressiona Escape
- **THEN** o painel fecha e o foco volta ao gatilho

#### Scenario: Atalho de interrogação
- **WHEN** o usuário pressiona `?` fora de um campo
- **THEN** abre o diálogo de atalhos, que inclui o link Abrir Central de Ajuda
