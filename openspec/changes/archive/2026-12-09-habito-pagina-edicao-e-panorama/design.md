# Design

## Context

Hoje a edição é o `HabitoDrawer` (rota filha `/habitos/:id` de `HabitosPage`), com `HabitoCampos` num único formulário, `PATCH /habitos/{id}` parcial, `POST /{id}/pausar|reativar` e `GET /{id}/historico` (84 dias, calculado das execuções CONCLUIDO). O comparativo visual escolhido foi a opção 4 (edição) e a 5 (histórico). Motivação em proposal.md.

## Goals / Non-Goals

**Goals:**
- Reaproveitar `HabitoCampos`, a validação por campo e o `PATCH` parcial existentes, sem endpoint novo de edição.
- Panorama calculado na leitura, sem tabela nova, no padrão do `HabitoHistoricoService`.

**Non-Goals:**
- Criar hábito em página (continua drawer `/habitos/nova`).
- Log de pausas/reativações ou dia "pulado"; edição de dias passados.
- Notificações ou lembretes baseados na classificação.

## Decisions

1. **Página fora do `HabitosPage`**: `/habitos/:id` vira rota irmã (não filha); `nova` continua filha e `historico` é rota estática. O React Router prioriza estáticas sobre `:id`. URLs de links existentes não mudam. Alternativa: manter o drawer e só reorganizar, descartada por não resolver o "salvar tudo de uma vez".
2. **Salvar por seção com `PATCH` parcial**: cada seção monta só seus campos (Como medir: título, duração/unidade/meta; Agenda: dias, horário; Lembretes; Descrição/tags/objetivos). Reusa o desserializador que já distingue campo ausente de nulo. Evita `PUT` completo e corrida entre seções.
3. **Uma seção em edição por vez**, com confirmação ao trocar: simplifica o "alterado" por seção (a regra de comparação por conjuntos de `ui-habito-descarte-alteracoes` é reaproveitada) e o aviso de saída.
4. **Panorama no backend, não no front**: o front não tem os 84 dias de todos os hábitos e N chamadas a `/historico` seriam N+1. Novo `HabitoPanoramaService` faz uma consulta agregada de cumprimentos por hábito nos últimos 28 dias (BRT, `Clock` injetado) e classifica em memória. `GET /habitos/panorama` fica antes de `/{id}` no controller só por clareza (Spring já prefere o literal).
5. **Regras de classificação como constantes nomeadas** (7 dias parado, 50% e queda de 15 pontos para atenção) no serviço, não em configuração: são premissas de produto que podem mudar, e uma constante é a menor forma de ajustá-las.
6. **Aderência de hábito por quantidade** usa o dia com meta atingida (`HabitoMetricaDia`); de hábito por tempo, o dia com cumprimento suficiente (mesma regra do histórico).
7. **Contrato**: DTO `HabitoPanoramaResponse` com enum `ClassificacaoHabito` e aderência `@Nullable`; regenerar `openapi.json` e os tipos (web e MCP); validar o Kotlin do mobile.

## Risks / Trade-offs

- [Limiares chutados (7 dias, 50%, 15 pontos)] → constantes isoladas e cenários de limite nos testes; revisar com uso real.
- [Specs do drawer ficam contraditórias] → ver Migration Plan; reconciliar antes do archive.
- [Mais cliques para editar (Editar → Salvar)] → aceito pela segurança de abrir em leitura; revisar se atrapalhar.
- [Consulta agregada pesada com muitos hábitos] → janela fixa de 28 dias e uma consulta; sem paginação nesta versão (limite natural de hábitos por usuário).
- [Dois estados de erro (seção e página) e três de pausa] → cobrir na matriz de testes 1+3+3.

## Migration Plan

1. Entregar página e endpoint atrás das mesmas URLs; remover a rota filha `:id` e o modo editar do `HabitoDrawer` no mesmo PR.
2. Reconciliar `ui-habito-drawer-estado`, `ui-habito-descarte-alteracoes` e `ui-habito-historico` com deltas MODIFIED/REMOVED (trocar "drawer" por "página") antes do archive; a seção de histórico por hábito continua, só muda de lugar.
3. Rollback: reverter o PR; sem migração de dados nem de banco.

## Open Questions

- Pausados entram numa seção recolhida do histórico numa próxima versão? (não afeta o contrato atual)
