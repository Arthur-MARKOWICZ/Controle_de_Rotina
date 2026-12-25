# Proposal

## Why

Aprovar um plano sem entender a lógica reduz a confiança nele (issue #231). Hoje só o rascunho mostra "prazo · prioridade", calculado no front em relação a hoje: não diz o que o motor decidiu, ignora reserva de projeto e saldo, e some depois da aprovação.

## What Changes

- O motor registra, em cada bloco, o motivo da decisão com os dados usados naquele momento; a API devolve esse motivo.
- Todo bloco (tarefa ou hábito, rascunho ou aprovado) mostra o motivo em texto, inclusive os adicionados à mão e os iniciados fora do plano.
- Planos gerados antes desta mudança mostram "Motivo não registrado".
- Cada item que não coube passa a dizer quanto ficou de fora e o prazo, quando houver, e ganha um link para abrir a tarefa ou o hábito. As ações que já existem no aviso de conflito continuam.
- O export de dados do usuário inclui o motivo.

Fora de escopo: telas do mobile e do MCP (só o contrato muda para eles), mudar o score ou a alocação, explicar por que o bloco não caiu num dia anterior.

## Capabilities

### New Capabilities

- `plano-motivo-bloco`: o motivo registrado em cada bloco do plano e nos itens não alocados.

### Modified Capabilities

- `ui-plano-dia`: exibição do motivo em cada bloco e ações por item que não coube.

## Impact

- Backend: motor (`planner/motor`), serviços que criam `BlocoPlano`, migration `V49`, `BlocoPlanoResponse`, `ItemNaoAlocadoResponse`, `ExportService`.
- Contrato: `contract/openapi.json` e tipos gerados do front e do MCP (campos novos, aditivos).
- Frontend: `home/justificativa.ts`, `BlocoCard`, `BlocoExecucaoItem`, `HomePage`, `ConflitoBanner`, ajuda do plano.
