# Proposal

## Why

Editar um hábito hoje acontece num drawer de ~560 linhas que mistura formulário, Estado, Zona de risco e histórico numa rolagem só, e salvar tudo de uma vez torna erro e descarte difíceis de entender. Além disso, o usuário só enxerga o histórico de um hábito por vez, dentro desse drawer: não há visão de "como estou indo" entre todos os hábitos.

## What Changes

- **Editar hábito vira página** `/habitos/:id` (no lugar do drawer): abre em modo leitura com cartões-resumo por seção (Como medir, Agenda, Lembretes, Descrição) e cada seção tem seu próprio "Editar", que salva só ela. Badge de status, Pausar/Reativar, sequência, Zona de risco e histórico do hábito ficam na página.
- **Nova página de histórico** `/habitos/historico`: lista os hábitos ativos classificados em **Em dia / Atenção / Parado**, ordenados por risco, com a razão em texto e link para a página do hábito.
- **Novo endpoint** `GET /habitos/panorama` que devolve, por hábito ativo, aderência, sequência e a classificação.
- Criar hábito (`/habitos/nova`) **continua no drawer** (premissa registrada no design).
- A rota do drawer de edição (`/habitos/:id` como filha de `/habitos`) é removida.

## Capabilities

### New Capabilities
- `ui-habito-pagina`: página de edição do hábito com leitura, edição e salvamento por seção, estado e zona de risco.
- `habito-panorama`: cálculo e API do panorama de aderência e classificação dos hábitos ativos.
- `ui-habito-panorama`: página de histórico que exibe o panorama e leva a cada hábito.

### Modified Capabilities
<!-- Specs ui-habito-drawer-estado, ui-habito-descarte-alteracoes e ui-habito-historico descrevem o drawer de edição; ver design.md (Migration Plan) para a reconciliação. -->

## Impact

- Frontend: `HabitoDrawer.tsx` (edição sai; criação fica), novo `HabitoPaginaPage`, `HabitosPage.tsx` (links e rotas), `App.tsx`, estilos em `styles/habitos.css`, testes.
- Backend: `HabitoController` (+`/panorama`), novo serviço de panorama, DTOs; reaproveita `HabitoHistoricoService`/execuções.
- Contrato: `contract/openapi.json` e tipos gerados (web e MCP) precisam ser regenerados; modelos Kotlin do mobile são validados contra ele.
- Proxy: nenhum prefixo novo (`/habitos` já existe).
- Specs existentes de drawer ficam parcialmente obsoletas.
