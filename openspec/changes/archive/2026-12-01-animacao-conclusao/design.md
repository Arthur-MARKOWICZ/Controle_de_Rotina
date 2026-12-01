# Design

## Context

Hoje a conclusão está repetida em cinco pontos da web (`TarefaCard`, `HabitoCard`, `HabitoDoDiaLista`, `HomePage`, `SessaoAtivaContext`). Cada um chama a API, mostra o toast de XP (`mensagensFeedbackXp`) e dá refetch, e o card some pela lista nova. No Android, `HojeTela`, `TarefasTela` e `HabitosTela` chamam `vm.concluir(...)` e a `LazyColumn` (com `key`) só remove o item.

O servidor já distingue parcial: o concluir direto de hábito envia `minutos`, `suficiente` só é verdadeiro com minutos ≥ meta, o XP segue os minutos e a sequência ignora o tempo (spec `habito-historico`). `ExecucaoResponse` devolve `xp` mas não os minutos dedicados. O tema escuro existe na web (`ThemeProvider`) e no Android (`Tema.kt`). Veja `proposal.md` para a motivação.

## Goals / Non-Goals

**Goals:**
- Uma animação só, igual para tarefa e hábito, com um único ponto de implementação por plataforma.
- Nenhuma mudança no servidor nem no contrato.
- Acessível: movimento reduzido sem perder informação, parcial nunca só por cor.

**Non-Goals:**
- Unificar a lógica de chamada da API dos cinco pontos. Só o que é visual vira compartilhado.
- Biblioteca de animação ou confete.
- Qualquer coisa da #110 (quantidade e métricas novas).

## Decisions

**D1. Hook `useConclusaoAnimada` na web, com estado local por item.**
Um hook devolve `{ estado, reduzido, concluir }`, com `estado` em `ocioso | animando | saindo`. O componente chama `concluir(async () => api...)`: o hook espera a promessa, só então vai para `animando` e, depois de um timer de 1300 ms (900 ms com movimento reduzido, para o estado final ser lido; `duracaoConclusaoMs` expõe esse valor), vai para `saindo`, quando chama o `onSaiu()` que faz o refetch. Escolhi o timer em vez de `onAnimationEnd` porque o fim não depende de qual keyframe termina por último e vale também sem movimento. As classes CSS ficam em `styles/conclusao.css`, só com os tokens existentes e as variáveis `--dur-*` e `--ease-out`.
- Alternativa descartada: biblioteca (framer-motion). Traria dependência para três keyframes.
- Alternativa descartada: animar antes da resposta (otimista). Um 409 ou 500 deixaria um card "concluído" que volta, o que quebra a confiança no check.

**D2. O refetch passa a vir depois da animação.**
Hoje `await refrescarDoDia()` roda logo após o 2xx e o card some na hora. Com o hook, o XP e o toast saem no 2xx como antes, mas o refetch da lista só dispara em `saindo`. Assim o item continua montado durante a animação. Em movimento reduzido, `animando` dura zero e a transição é imediata.
- Risco: outro refetch no meio (foco da aba) tirar o item da lista antes da hora. Mitigação: o card guarda o `id` em `concluindo` no estado local e a lista não desmonta um item nesse estado.

**D3. Parcial calculado no cliente, a partir de dados que o cliente já tem.**
No concluir direto o cliente conhece `minutos` (do diálogo) e `habito.duracaoMinutos`. Parcial = `minutos < duracaoMinutos`, a mesma regra de `suficiente`. Uma função pura `resultadoConclusaoHabito(minutos, duracao)` devolve `META` ou `PARCIAL` e o rótulo. No Finalizar pelo timer a resposta não traz minutos, então fica `META` sem selo (ver o fora de escopo do proposal).
- Alternativa descartada: devolver `minutosDedicados` e `suficiente` em `ExecucaoResponse`. Muda o contrato e as três plataformas por um selo que vive uns segundos. Pode voltar na #110, que mexe nessa resposta de qualquer modo.

**D4. "+N XP" flutuante é decorativo.**
O chip sobe com `aria-hidden`; o toast `role="status"` continua sendo a informação acessível. O selo de parcial é texto real no card, com `aria-label` completo.

**D5. Android: `animateItem()` e estado visual no ViewModel da tela.**
A saída usa `Modifier.animateItem(fadeOutSpec, placementSpec)` da `LazyColumn`; o check e a varredura usam `animate*AsState`/`Animatable` em um composable `ConclusaoCard` compartilhado em `ui/`. O ViewModel expõe `concluindo: Set<String>`: o id entra após o 2xx e só sai da lista quando a animação avisa o fim. O háptico usa `LocalHapticFeedback` (`HapticFeedbackType.Confirm`, com `LongPress` como fallback) uma vez por conclusão bem-sucedida. As animações do Compose já respeitam a escala de animação do sistema; com escala 0 o `ConclusaoCard` pula direto ao estado final.
- A saída da lista usa o `key` já existente. Não há dependência nova.

**D6. Cores.**
Web: `--success`/`--success-bg` e `--warning`/`--warning-bg`. Android: os equivalentes de `Paleta.kt`. Nenhum hexadecimal novo.

**D7. Hábito por quantidade (#110): efeito por lançamento confirmado.**
O card de `METRICA` não "conclui": o valor muda a cada toque e o card fica na lista. Depois que a API confirma um lançamento, o cliente compara o resultado com o último estado confirmado: chip "+N XP" se `xpDoDia − xpAnterior > 0` (sem toast por toque); celebração sem recolher quando o estado passa de `VAZIO`/`PARCIAL` para `COMPLETO`; toast "Nível N!" se o nível subiu. O contador continua otimista (D9 da #110) e reverte em falha; o efeito nunca roda antes da confirmação. No Android o háptico só dispara no cruzamento da meta. A fonte do chip é a diferença de `xpDoDia`, então a #111 não exige nada além do que a resposta do lançamento da #110 já traz.

**D8. Limites do Android.** O concluir direto de hábito no app não pergunta minutos, então não há parcial de hábito por tempo no Android, e a barra de sessão (`SessaoBarra`) não é um card, então não anima; ambos estão na spec como comportamento da web.

## Risks / Trade-offs

- [Animar atrasa a saída do item e pode parecer lento ao concluir vários seguidos] → duração total ≤ ~1,3 s e cliques em outros cards continuam livres durante a animação.
- [Os cinco pontos de conclusão ficam divergentes] → todos passam pelo mesmo hook e há um teste por ponto, no mínimo para o erro (sem animação) e o caminho feliz.
- [Teste de animação instável no Vitest] → o hook expõe um `duracao` injetável e os testes usam `0`; a classe CSS é verificada, não o frame.
- [Parcial inferido no cliente pode divergir do servidor] → a regra é uma linha e o histórico (servidor) continua sendo a fonte da verdade. Um teste de regra cobre o limite exato (meta igual = `META`).
- [Dois selos competindo: "Meta batida" vs sequência] → o selo aparece só durante a animação (cerca de 2 s) e some com o refetch; não é persistente.

## Open Questions

- Durante o selo, mostrar também "Faltaram 5 min"? Já existe esse texto no histórico; a revisão de UI decide sem mudar specs nem tarefas.
