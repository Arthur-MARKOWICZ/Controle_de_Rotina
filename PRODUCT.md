# Product

<!-- impeccable:product-schema 1 -->

## Platform

web (React/Vite), Android (Compose Multiplatform / APK via GitHub Releases; iOS fora de escopo nesta fase) e servidor MCP (para agentes).

## Users

**Estágio atual:** transição de uso pessoal para beta externo com público inicial no Brasil.

**ICP inicial (Brasil):** devs, profissionais de tecnologia e estudantes de TI no Brasil que conciliam trabalho, estudos, projetos pessoais e hábitos na mesma semana e já utilizam ferramentas técnicas (Google Calendar, GitHub, Notion, Slack ou agentes via MCP).

**Problema prioritário:** o atrito e a culpa do replanejamento manual constante quando tarefas acumulam e a capacidade real da semana não fecha.

## Product Purpose

Rotina é um assistente de planejamento automático de rotina. O usuário informa o que precisa fazer, quanto tempo estima e até quando precisa estar pronto; o sistema monta um plano executável para os próximos dias, e o usuário aprova ou ajusta, executa os blocos e acompanha o progresso. Sucesso é sair de uma lista de tarefas para um dia planejado sem precisar decidir manualmente quando fazer cada coisa.

O momento de ativação é **gerar e aprovar o primeiro plano com base na capacidade real**.

## Positioning

O diferencial é o motor de planejamento (capacidade + prazos + prioridade → plano por dia, com revisão e aprovação). Não é "um Todoist com XP" nem um RPG de produtividade. A gamificação por XP é feedback leve de progresso, não o núcleo.

**Posicionamento:** assistente brasileiro de planejamento automático unificado da rotina (trabalho + estudo + projetos + hábitos), com motor de planejamento por capacidade/prazos/prioridades, propostas de replanejamento sob aprovação explícita do usuário, integrações técnicas (Google Calendar, GitHub, Notion, Slack, iCal e MCP), gamificação leve por XP e preço em reais — alternativa transparente e acessível frente aos auto-schedulers em dólar (como Motion, Sunsama e Akiflow).

**Anti-escopo explícito:** não competir como app genérico de hábitos (Loop, HabitNow, Mini Hábitos), nem como planejador exclusivo de concursos/estudos (Estudaqui, Estudei, AprovAÇÃO), nem como RPG de produtividade (Habitica).

**Lançamento inicial:** estritamente **B2C individual**. B2B e contas compartilhadas/equipes ficam **atualmente indisponíveis, mas como opção futura**.

**Dados de saúde:** o produto fica **fora do escopo de dados clínicos ou sensíveis de saúde** (LGPD).

## Operating Context

- Fluxo: cadastrar tarefas → duração, prazo e prioridade → gerar plano → revisar e aprovar → executar blocos com timer → concluir e ganhar XP → histórico.
- Superfícies: tarefas (casa do app), decidir, projetos, objetivos, plano do dia, hábitos, capacidade semanal, calendário, histórico, tags, revisão da semana.
- Clientes: web (React/Vite) e app Android (Compose Multiplatform, `mobile/`), mais um servidor MCP para agentes. O app abre em Tarefas; o plano é sob demanda (`plans/ui/ui-ia-nav-tarefas-primeiro.md`).
- Temas claro e escuro, ambos suportados.

## Capabilities and Constraints

- Motor de planejamento com capacidade semanal por dia, exceções por data, janelas de horário, recorrência, desconto de compromissos do Google Calendar na capacidade, conflitos explícitos e propostas de replanejamento com aprovação do usuário. Contas novas nascem com seg–sex 4h.
- Execução com timer, XP leve, hábitos, projetos, objetivos, revisão semanal e calibração de estimativas.
- Integrações: Google Calendar, GitHub, Notion (importação pontual), Slack, feed iCal e servidor MCP.
- Restrições reais atuais: ainda sem cobrança/tiers de conta (`#271`) e sem telemetria/métricas de ativação e retenção instrumentadas (`#285`).
- Contrato OpenAPI (`contract/openapi.json`) é a fonte dos formatos da API.

## Brand Commitments

- Nome "Rotina".
- Nenhuma cor, logo ou tipografia é fixa: a identidade visual pode ser substituída (confirmado em 2026-11-24).

## Evidence on Hand

Ainda não há clientes externos nem métricas próprias de uso ou retenção. Isso fica destravado pela instrumentação (`#285`) e por um beta fechado. Sem depoimentos. Não inventar dados.

## Monetization Hypothesis

Hipótese sujeita à validação (entrevistas, beta com `#285`, fake door e pré-venda manual antes de implementar `#271`):

- **Free:** núcleo de planejamento utilizável + 1 calendário Google somente-leitura (Opção B aprovada, para não derrubar ativação no Dia 0).
- **Pro (hipótese):** sincronização completa de calendários + demais integrações técnicas avançadas (GitHub, Notion, Slack e MCP de escrita), com faixa de preço em reais ainda a ser validada antes de construir cobrança.

## Product Principles

1. O plano é o produto: toda tela deve aproximar a pessoa de um dia planejado e aprovado.
2. Sugerir, nunca impor: o sistema propõe, o usuário revisa e aprova.
3. Gamificação discreta: XP reconhece progresso sem transformar a rotina em jogo.
4. Honestidade sobre o tempo: conflitos e capacidade aparecem com clareza, sem alarme exagerado.

## Accessibility & Inclusion

Meta WCAG AA nos dois temas; prioridade e estado nunca comunicados só por cor (já há teste de contraste dos tokens).
