# Proposal

## Why

"Entregar relatório toda sexta" precisa ser recriada toda semana: hábitos não cobrem tarefa com prazo e estimativa (issue #224, OPP-008).

## What Changes

- Tarefa raiz com prazo pode ter recorrência `DIARIA`, `SEMANAL` ou `MENSAL`.
- Concluir a ocorrência atual cria a próxima, uma única vez, com prazo calculado pelo calendário (BRT), pulando datas já passadas.
- Quem configura escolhe se as subtarefas são copiadas para as próximas ocorrências.
- Ao cancelar uma tarefa recorrente, a web pergunta: encerrar a repetição ou pular para a próxima.
- Excluir a ocorrência atual encerra a repetição.
- Contrato OpenAPI, tipos gerados (web e MCP) e exportação LGPD passam a carregar os campos novos.

Fora do escopo: configurar recorrência no mobile, no MCP e no quick-add; intervalos ("a cada 2 semanas"), dias específicos da semana, data de término; data de início (a próxima ocorrência fica visível assim que é criada).

## Capabilities

### New Capabilities
- `tarefa-recorrencia`: regra de repetição de tarefa e geração da próxima ocorrência.
- `ui-tarefa-recorrencia`: configuração, indicação e pergunta de cancelamento na web.

### Modified Capabilities

Nenhuma.

## Impact

- Backend: pacote `tarefa` (entidade, DTOs, novo serviço), caminhos de conclusão em `execucao` e na hierarquia, migração Flyway, `ExportResponse`.
- Web: formulário/edições avançadas da tarefa, card, cancelamento na ficha e na revisão semanal.
- `contract/openapi.json` e `schema.d.ts` (web e MCP). Sem endpoint ou prefixo novo, logo sem mudança de proxy. Sem dependência nova.
