# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3: um caminho feliz, três anomalias (com a verificação de que o estado não mudou) e três erros (a mensagem de erro exibida ou o tipo concreto da exceção).
- Mocks do Vitest usam `vi.mocked(...)`, nunca `.mock` direto no export tipado.
- Não há endpoint, migration nem prefixo de controller novos; `contract/openapi.json` e `API_PROXY.md` não mudam.
- Depois de cada grupo, `npm run build` (web) ou `./gradlew :shared:jvmTest` (Android) precisa passar.
- Ao fechar, elevar o piso de cobertura da stack, se o medido subiu (regra do `AGENTS.md`).

## 1. Web: regra e hook

- [x] 1.1 Criar `resultadoConclusaoHabito(minutos, duracao)` em `frontend/frontend-web/src/habito/` devolvendo `META` ou `PARCIAL` e o rótulo ("Meta batida" / "Parcial 25/30 min"), conforme a spec. Verificar em teste unitário:
  - **Feliz:** 25 de 30 devolve `PARCIAL` com "Parcial 25/30 min".
  - **Anomalias:** 30 de 30 devolve `META` (limite exato); 60 de 30 devolve `META`; duração 1 e minutos 1 devolve `META`.
  - **Erros:** minutos 0, negativo ou `NaN` e duração 0 lançam `RangeError`, nunca devolvem selo.
- [x] 1.2 Criar o hook `useConclusaoAnimada` (estados `ocioso → animando → saindo`, `duracao` injetável, limite de segurança de 1,5 s) e `styles/conclusao.css` com varredura, check, pop, anel e "+N XP" usando só tokens `--success*`, `--warning*`, `--dur-*` e `--ease-out`. Verificar em teste do hook:
  - **Feliz:** promessa resolvida leva a `animando` e depois a `saindo`, e `onSaiu` roda uma vez.
  - **Anomalias:** segundo `concluir` durante `animando` é ignorado (a API é chamada uma vez); desmontar no meio não chama `onSaiu`; `duracao` 0 vai direto a `saindo`.
  - **Erros:** a promessa rejeitada deixa o estado em `ocioso` e relança a falha para o toast; um 409 ou 500 não chama `onSaiu`; resposta HTML do proxy (erro de parse) deixa `ocioso`.
- [x] 1.3 Cobrir `prefers-reduced-motion` no CSS (sem keyframes, só o estado final) e adicionar um teste em `design-system.css.test.ts` que falha se `conclusao.css` tiver animação fora do bloco de `reduce`. Verificar rodando o teste, e conferir `design-system.contrast.test.ts` com os pares `--warning`/`--warning-bg` e `--success`/`--success-bg` (já existem; confirmar que passam).

## 2. Web: pontos de conclusão

- [x] 2.1 Usar o hook em `TarefaCard` e `HomePage` (bloco de tarefa) e manter o toast de XP. Verificar em `TarefaCard.test.tsx` e `HomePage.test.tsx`:
  - **Feliz:** 2xx com `ganhoNesteRequest` 25 aplica a classe de animação, mostra "+25 XP" e só então faz o refetch.
  - **Anomalias:** sem `xp` na resposta, sem chip "+N XP"; clique duplo envia uma só conclusão; lista com o último item vai ao estado vazio depois da animação.
  - **Erros:** 409, 500 e HTML do proxy mantêm o card pendente, sem classe de animação, com a mensagem de erro exibida e o refetch não chamado.
- [x] 2.2 Usar o hook em `HabitoCard`, `HabitoDoDiaLista` e `HomePage` (bloco de hábito) com o selo de `resultadoConclusaoHabito` no concluir direto; Finalizar (`SessaoAtivaContext`) usa a animação verde sem selo. Verificar em `HabitoCard.test.tsx`, `HabitoDoDiaLista.test.tsx` e `SessaoAtivaContext.test.tsx`:
  - **Feliz:** concluir direto com 25 de 30 mostra "Parcial 25/30 min" e a classe de parcial, sem o anel verde.
  - **Anomalias:** 30 de 30 mostra "Meta batida"; cancelar o diálogo de minutos não anima nem envia; Finalizar pelo timer anima sem selo.
  - **Erros:** servidor 400 "Minutos informados inválidos" mantém o hábito pendente sem animação; 500 mantém o card e mostra a mensagem; falha na rede idem.
- [x] 2.3 Verificar com movimento reduzido (`matchMedia` simulado) em um teste por ponto de conclusão: o selo e o check aparecem sem classe de movimento, e o toast tem `role="status"`. Verificar também no navegador (`npm run dev`) nos temas claro e escuro: o card varre, anima e recolhe, e o selo âmbar tem contraste legível. Registrar o que foi visto na descrição do PR.

## 3. Android

- [x] 3.1 Criar a regra `resultadoConclusaoHabito(minutos, duracao)` em `dominio/` (mesma função e mesmos rótulos do web). Verificar em teste de `commonTest`:
  - **Feliz:** 25 de 30 devolve parcial com "Parcial 25/30 min".
  - **Anomalias:** 30 de 30 e 60 de 30 devolvem meta batida; duração 1 e minutos 1 devolve meta batida; o rótulo não muda com minutos maiores que a duração.
  - **Erros:** minutos 0, negativo e duração 0 lançam `IllegalArgumentException`.
- [x] 3.2 Criar `ConclusaoCard` em `ui/` (varredura, check, pop, "+N XP", `animateItem()` na saída) usando `Paleta.kt`, com pulo direto ao estado final quando a escala de animação do sistema é 0. Adicionar `concluindo: Set<String>` nos ViewModels de Hoje, Tarefas e Hábitos (o id entra no 2xx e só sai da lista no fim da animação). Verificar em testes de ViewModel (`commonTest`):
  - **Feliz:** sucesso de `concluir` põe o id em `concluindo` e o remove quando a animação sinaliza o fim.
  - **Anomalias:** segunda chamada com o mesmo id em `concluindo` não envia de novo; erro de rede não deixa id preso em `concluindo`; lista vazia depois do último item não quebra.
  - **Erros:** 409 e 500 mantêm o item pendente, sem entrar em `concluindo`, com a mensagem de erro no estado; resposta malformada idem.
- [x] 3.3 Disparar o háptico curto (`HapticFeedbackType.Confirm`, com `LongPress` de fallback) só no sucesso, uma vez por conclusão, em `HojeTela`, `TarefasTela` e `HabitosTela`. Verificar com um teste de ViewModel/evento que o sinal de háptico é emitido uma vez no sucesso e não é emitido em 409, 500 nem em segunda conclusão do mesmo id.
- [x] 3.4 Rodar `./gradlew :shared:jvmTest :shared:koverHtmlReportJvm :shared:koverVerifyJvm` e instalar o app no aparelho (ou emulador): conferir nos temas claro e escuro que a conclusão anima, que o parcial usa âmbar com o selo, e que com "Remover animações" ligado o card vai direto ao estado final. Registrar o resultado na descrição do PR.

## 5. Hábito por quantidade (#110)

- [x] 5.1 Web: `HabitoMetricaItem` mostra o chip "+N XP" (variação de `xpDoDia`), celebra ao cruzar a meta sem recolher o card e mostra o toast "Nível N!" quando o nível sobe, tudo só depois da confirmação da API (`duracaoConclusaoMs` exportado do hook; `.conclusao--xp-solto` no CSS). Verificar em `HabitoMetricaItem.conclusao.test.tsx` (11 casos): lançamento com ganho, cruzar a meta, continuar acima, desfazer, cruzar de novo, subida de nível, movimento reduzido (cruzar e comum), falha 500/timeout/HTML do proxy e o efeito que some sozinho.
- [x] 5.2 Android: o mesmo comportamento em `HabitoMetricaCard`/`HabitosViewModel`, com háptico só ao cruzar a meta. Verificar em testes de ViewModel e de regra pura (≥ 7) e `./gradlew :shared:jvmTest :shared:koverVerifyJvm`.

## 4. Fechamento

- [x] 4.1 Rodar `cd frontend/frontend-web && npm run build && npm run test:coverage` e `cd mobile && ./gradlew :shared:jvmTest :shared:koverVerifyJvm`. Verificar que tudo passa e subir o piso de cobertura de cada stack para o medido, arredondado para baixo.
- [x] 4.2 Marcar a issue #111 no PR (`Closes #111`) e confirmar que o PR da #110 não conflita em `HabitoCard.tsx` e `HabitosTela.kt` (rebase se necessário).

## Workflow follow-up

- Arquivar a change depois do review e do merge, e conferir que `ui-conclusao-animacao` aparece em `openspec list --specs`.
- Decidir na #110 se `ExecucaoResponse` passa a trazer `minutosDedicados` e `suficiente`, o que permitiria o selo de parcial também no Finalizar pelo timer e nas listas.
