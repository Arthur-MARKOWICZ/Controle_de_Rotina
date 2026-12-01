# Proposal

## Why

A issue #111 pede animações ao concluir hábitos e tarefas. Hoje concluir só dispara um toast "+N XP" e o card some no refetch, sem nenhuma resposta visual no próprio item. Para hábito falta também mostrar, no momento da conclusão, que a meta não foi inteira (ex.: 15 de 20 minutos). O backend já trata isso: `suficiente` só é verdadeiro com 100% da meta, e o XP e a sequência já dependem dos minutos informados (spec `habito-historico`). Só a UI não mostra. Esta fatia fica na branch `110_111_melhorando_habitos`, junto com a #110, e não depende dela.

## What Changes

- **Animação única de conclusão** (web e Android), aprovada no mock `.impeccable/mocks/animacoes-111-v2.html`: uma faixa verde varre o card, o check se desenha, o card dá um "pop" com um anel verde, o "+N XP" sobe e some, e então o card recolhe da lista. Vale para tarefa e hábito, nos mesmos pontos em que hoje há toast de XP.
- **Hábito parcial no momento de concluir**: se o concluir direto foi com minutos abaixo da duração do hábito, a animação usa âmbar (sem anel verde) e o card mostra "Parcial 25/30 min" em vez de "Meta batida". Usa a mesma regra de `suficiente` do histórico, sem cálculo novo no servidor.
- **Item só recolhe depois do sucesso**: nada anima antes da resposta 2xx. Em erro, o card fica como estava e só aparece o toast de erro.
- **Movimento reduzido**: com `prefers-reduced-motion` (web) ou escala de animação zero (Android), o movimento some e o estado final (check marcado, selo de parcial) aparece de uma vez.
- **Tema escuro**: as cores da animação saem dos tokens de tema (`--success`, `--success-bg`, `--warning`, `--warning-bg`, que já estão no teste de contraste), sem cor fixa. No Android, as mesmas cores vêm de `Paleta.kt`/`Tema.kt`.
- **Android**: `animateItem()` na saída do card, check e varredura em Compose, e um toque de vibração curto (`HapticFeedback`) ao concluir.
- Sem endpoint novo, sem migration, sem mudança em `contract/openapi.json`.

Fora de escopo:
- Controle rápido de quantidade (−/+ e atalhos) e métricas além de minutos (páginas, flexões): é a #110.
- Selo de parcial persistente em lista de hábitos do dia ou da semana: a resposta de `HabitoDoDiaResponse` não traz os minutos dedicados. O histórico por dia já mostra "Faltaram N min".
- Parcial ao finalizar pelo timer: o cliente não recebe os minutos dedicados na resposta. Esse caminho só ganha a animação verde padrão.
- Animação diferente para subida de nível ou "dia completo". O toast "Nível N!" continua como está.
- Biblioteca de confete ou de animação.

## Capabilities

### New Capabilities
- `ui-conclusao-animacao`: o feedback visual ao concluir tarefa ou hábito, na web e no Android. Cobre a animação padrão, o estado parcial do hábito, o momento em que o item sai da lista, o movimento reduzido e o tema escuro.

### Modified Capabilities

(nenhuma: o comportamento do servidor e as specs `habito-historico` e `ui-habito-historico` não mudam)

## Impact

- **Web** (`frontend/frontend-web`): `TarefaCard`, `HabitoCard`, `HabitoDoDiaLista`, `HomePage` (blocos de hábito e tarefa), `SessaoAtivaContext` (Finalizar); um hook e um estilo compartilhados em `styles/`. Os tokens já existem.
- **Android** (`mobile/shared`): `HojeTela`, `TarefasTela`, `HabitosTela`, `Paleta.kt` e os ViewModels que chamam `concluir`.
- **Testes**: componentes com `prefers-reduced-motion` e em erro; contraste dos pares usados (`--warning` sobre `--warning-bg` já coberto); testes de ViewModel e de regra no Android.
- Sem proxy novo (`API_PROXY.md` não muda) e sem regenerar o contrato.
