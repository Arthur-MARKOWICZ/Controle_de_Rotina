# Design

## Context

Motivação em `proposal.md`. Estado atual que condiciona a abordagem:

- `create_tarefa` e `update_tarefa` ficam em `server.ts` e montam o corpo campo a campo. Um campo não copiado some em silêncio. Hábitos e projetos, em `ferramentas-rotina.ts`, já repassam `objetivoIds`.
- No backend, o PATCH de tarefa distingue campo ausente de `null` pela presença no JSON. `JSON.stringify` omite `undefined`, então ausente no agente chega ausente na API.
- O agente só acessa o que está em `ROTAS_AGENTE` (`JwtAuthenticationFilter`). Itens e evolução existem, mas hoje respondem 403 para ele.
- O MCP não registra nenhum prompt ainda. O SDK em uso oferece `registerPrompt`.
- `lancar_metrica_habito` já mostra o problema de repetir uma soma; aqui a API aceita id do cliente.

## Goals / Non-Goals

**Goals:** cobrir as metas com ferramentas finas sobre a API, e manter a regra de aprovação no texto que o agente lê.

**Non-Goals:** garantir por código que o agente esperou a aprovação. O MCP não enxerga a conversa; o controle final é a confirmação de ferramentas do cliente.

## Decisions

### 1. `objetivoIds` nas tarefas

Mesmo formato dos hábitos: `uuids.optional()` ao criar, `uuids.nullable().optional()` ao editar. No corpo, `objetivoIds: body.objetivoIds`, sem `?? []`, que apagaria os vínculos a cada edição. Um teste confere o corpo enviado, e não só a resposta.

### 2. Ferramentas novas em `ferramentas-rotina.ts`

| Ferramenta | Rota |
|---|---|
| `list_itens_objetivo` | `GET /objetivos/{id}/itens` |
| `evolucao_objetivo` | `GET /objetivos/{id}/evolucao` |
| `list_lancamentos_objetivo` | `GET /objetivos/{id}/lancamentos` |
| `lancar_avanco_objetivo` | `POST /objetivos/{id}/lancamentos` |
| `corrigir_lancamento_objetivo` | `PATCH /objetivos/{id}/lancamentos/{lancamentoId}` |

Os nomes seguem `objetivo`, como os existentes. Não há ferramenta de remoção, pela regra "não destrutivas"; o `DELETE` também fica fora da lista do backend, para valer mesmo se alguém chamar a API direto.

### 3. Id do lançamento

Sem `lancamentoId`, o MCP gera um com `randomUUID`. Se a chamada falhar, o erro devolvido inclui `lancamentoId` e `data`; em tempo esgotado, falha de rede, resposta ilegível ou 5xx, inclui também a orientação de repetir com os dois (4xx não se resolve repetindo). Sem isso, o agente não teria como retentar com segurança.

O POST usa `AbortSignal.timeout` de 20s, abaixo do tempo de ferramenta dos clientes MCP (60s no SDK): se o cliente desistisse antes, o id se perderia e a repetição somaria duas vezes. A API responde 200 (e não 201) quando o id já existe; o MCP devolve um `aviso` de que nada foi somado.

A data padrão é calculada no MCP em `America/Sao_Paulo`, com `Intl.DateTimeFormat`, porque a API exige `data`.

### 4. Validação do alvo no esquema

`alvo` é um objeto com `valor` de 1 a 10000000, `unidade` e `habitoId` opcionais, e um `refine` que exige exatamente um dos dois. Os limites são os da API.

### 5. Um texto, duas portas

`roteiro-meta.ts` exporta `roteiroPlanejarMeta(id?)`. O prompt o devolve como mensagem de usuário, e a ferramenta como texto puro, com `readOnlyHint`. Decisão do usuário: o prompt vira comando nos clientes que suportam, e a ferramenta atende pedidos na conversa e clientes sem prompts.

*Alternativa descartada:* `instructions` do servidor. Seria enviado em toda sessão, mesmo quando ninguém fala de metas.

O texto é estático, salvo o id. Não embute dados da conta: o agente lê com as ferramentas, e o conteúdo não passa por dentro de uma instrução.

### 6. Capacidade no roteiro

O roteiro compara minutos por semana: hábitos de tempo ativos (duração × dias), tarefas pendentes ou em progresso com prazo nos próximos 7 dias (`list_tarefas`) e sugestões novas, contra a soma da capacidade desses dias (`get_capacidade_resolvida`, que exige `dataDe` e `dataAte`). Vincular um hábito existente não acrescenta minutos. Tarefas sugeridas entram na semana do prazo.

Hábito por quantidade não ocupa capacidade no planner e é criado como `METRICA` com `metaDiaria` e `unidade`, sem `duracaoMinutos` (a API recusa). O roteiro pede uma duração estimada só para a conta e manda dizer que é estimativa.

### 7. Vincular item existente

`objetivoIds` substitui o conjunto de metas em `update_habito`, `update_tarefa` e `update_projeto`. O roteiro manda ler o item e enviar as metas atuais mais a nova. Omitir esse passo removeria vínculos.

### 8. Tarefas criadas pelo agente

`avisarSemIssue` continua valendo em `create_tarefa`. O roteiro não muda isso.

## Risks / Trade-offs

- [O agente ignora a espera pela aprovação] → instrução explícita e repetida antes do passo de criar; clientes pedem confirmação para ferramentas de escrita; nada é excluído, então desfazer é simples.
- [Texto malicioso num título de tarefa] → o roteiro manda tratar conteúdo como dado.
- [Agentes já autorizados ganham rotas novas] → mesmo tipo de acesso, sem exclusão; a tela de autorização é atualizada.
- [Mais ferramentas no contexto do agente] → seis novas, com descrições curtas.
- [MCP novo com backend antigo] → as ferramentas novas respondem 403 ou 404 e as antigas seguem funcionando.

## Migration Plan

Backend primeiro (rotas liberadas), depois web e MCP. Sem migração de dados. Reverter o MCP não afeta o que já foi criado.
