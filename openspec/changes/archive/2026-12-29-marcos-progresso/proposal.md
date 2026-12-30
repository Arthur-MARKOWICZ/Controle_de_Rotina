# Proposal

## Why

O XP sobe, mas nada reconhece a constância ao longo dos meses (issue #242). Poucos marcos no Histórico, sem pop-up e sem recompensa, mostram esse progresso sem transformar a rotina em jogo.

## What Changes

- Marcos de **semanas cumpridas** (total, não seguidas) e de **horas por objetivo**, cada um concedido uma única vez e nunca retirado.
- Definição nova de **semana cumprida**: ao menos 80% dos minutos do plano aprovado foram concluídos.
- Verificação diária em segundo plano, que na primeira execução também reconhece o histórico anterior.
- Leitura dos marcos e das últimas 26 semanas pela API do Histórico.
- Na tela Histórico: linha no resumo do período em que houve marco, seção com os marcos recentes em Dia e Semana, e uma terceira visão **Marcos** com a faixa de semanas e a lista completa.
- Exportação de dados passa a incluir os marcos.

### Valores

Confirmados pelo usuário em 29/12/2026, junto com a regra dos 80% e a composição da tela:

| Item | Valor |
|---|---|
| Mínimo de dias com plano aprovado na semana | 3 |
| Marcos de semanas | 1, 4, 12, 26, 52 |
| Marcos de horas por objetivo | 10, 50, 100, 250 |
| Marcos recentes em Dia e Semana | 5 |
| XP, toast ou notificação por marco | nenhum |
| Histórico anterior | conta |

### Fora do escopo

Tela no Android (o app ainda não tem Histórico), ferramenta no MCP, marcos configuráveis, próximos marcos ou contagem do que falta, e sequência de semanas.

## Capabilities

### New Capabilities

- `marco`: regra da semana cumprida, concessão única dos marcos, leitura pela API e exportação.
- `ui-marco`: como os marcos aparecem nas visões Dia, Semana e Marcos do Histórico.

### Modified Capabilities

- `ui-historico`: o seletor Resumo/Tabela passa a valer só em Dia e Semana, porque a página ganha a visão Marcos.

## Impact

- Backend: tabela nova (migração `V50`), pacote `marco`, job diário, `HistoricoController`, `ExportService`.
- Contrato OpenAPI e `schema.d.ts` do front e do MCP.
- Front: `HistoricoPage`, `PeriodoNav` (também usado no Calendário), estilos, ajuda e página de privacidade.
- Proxy: o Nginx já encaminha `/historico/`; o Vite precisa dos dois caminhos novos. Sem dependência nem variável de ambiente nova.
