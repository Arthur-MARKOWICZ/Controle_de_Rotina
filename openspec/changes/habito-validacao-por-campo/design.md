# Design

## Context

- Web: `validarHabitoForm` devolve `HabitoFormErros` por campo, mas `HabitoDrawer.handleSubmit` reduz tudo a `primeiroErroHabito` num `InlineAlert` final; `HabitoCampos` não recebe erros e o form usa `noValidate`. Os campos já têm `id` estáveis (`habito-titulo`, `habito-duracao`, …).
- Mobile: `HabitosTela` só lista os hábitos do dia; `RotinaApi` não tem criar/atualizar/excluir hábito nem tags/objetivos. Navegação por `Destino` empilhado (`Navegacao.kt`). O padrão de erro de campo existente é `OutlinedTextField(isError, supportingText)`. A paleta (`Paleta.kt`) espelha os tokens web.
- O contrato `contract/openapi.json` já tem `POST /habitos`, `PATCH/DELETE /habitos/{id}`, `GET /tags` e `GET /objetivos`; nenhum DTO muda.
- Comparativo visual aprovado: `.ui-opcoes/h06-validacao-por-campo.html` (Web 2, Mobile 3).

## Goals / Non-Goals

**Goals:**
- Mesmas regras e mesmos textos de erro na web e no mobile.
- Erro sempre perto do campo e anunciável por leitor de tela; foco no primeiro inválido.

**Non-Goals:**
- Validação ao sair do campo (blur): só ao salvar, como hoje.
- Reordenar hábitos, pausar/reativar, histórico, métrica e lembrete "faltam" no formulário mobile: já existem em outras telas ou ficam para depois.
- Novo endpoint ou mudança de DTO.

## Decisions

**D1 - Lista ordenada de erros (web).** Nova função pura `errosEmOrdem(erros)` em `habitoForm.ts` devolve `{campo, idControle, rotulo, mensagem}[]` na ordem do formulário (título, descrição, unidade, meta, duração, dias, horário), substituindo `primeiroErroHabito` no drawer (a função fica se outros usam). *Alternativa:* mapa de refs por campo; mais acoplado ao React.

**D2 - Quem guarda o erro.** `HabitoDrawer` mantém `errosCampo` em estado e passa a `HabitoCampos` junto de um `onChange` que limpa só a chave editada. Os erros não são recalculados a cada tecla: só ao salvar (ver Non-Goals) e removidos por campo ao editar. *Alternativa:* revalidar a cada mudança; faria o erro "piscar" antes de o usuário tentar salvar.

**D3 - Resumo e anúncio.** O resumo é um bloco `position: sticky` no topo do corpo rolável do drawer, com `role="alert"`; as mensagens de campo são `<p id>` ligadas por `aria-describedby`, **sem** `role="alert"`, para não anunciar duas vezes (isso troca o `role="alert"` por campo sugerido na issue; o critério "leitor anuncia ao focar" continua atendido pelo `aria-describedby`). O foco vai ao primeiro campo por `element.focus()` + `scrollIntoView({block:'center'})`; cada item do resumo é um `<button type="button">` que faz o mesmo para o seu campo. Dias: o alvo é o primeiro atalho; `aria-invalid` fica no `fieldset` de dias, e a mensagem é `aria-describedby` dele.

**D4 - Altura do resumo em tela pequena.** Abaixo de 480px o resumo mostra só "N campos precisam de atenção" com um botão "Ver" que expande a lista; acima, a lista aparece aberta. *Alternativa:* sempre aberta; ocupa demais com 3 erros.

**D5 - Validação no mobile.** Objeto `ValidacaoHabito` em `shared/commonMain/dominio` com a mesma regra de `habitoForm.ts` e os mesmos textos, mais `HabitoFormEstado` e uma função `validar(estado): List<ErroCampo>` ordenada. Os limites (120, 2000, 30, 15, 100000) ficam em constantes testadas contra o `contract/openapi.json` (`maxLength`/`minimum`), para a divergência quebrar no CI. *Alternativa:* só confiar no servidor (400); perde o erro por campo.

**D6 - ViewModel e tela do formulário.** `HabitoFormViewModel` (estado imutável: valores, erros por campo, erro de servidor, `enviando`, `alterado`) e `HabitoFormTela` em tela cheia, como novo `Destino.HabitoForm(id: String?)`. Rolagem ao erro com `LazyColumn` + `animateScrollToItem` e `FocusRequester` por campo; o chip de pendências fica fixo sob a barra de título e percorre os erros em ciclo. O chip tem `contentDescription` com a contagem e `liveRegion` para anunciar a mudança do número. *Alternativa (descartada pelo usuário):* formulário em passos.

**D7 - Tags e objetivos no mobile.** `RotinaApi` ganha `listarTags()` e `listarObjetivos()`, com seletor multi-escolha em folha inferior. Sem criar tag/objetivo no celular: se a lista vier vazia, o seletor mostra "Nenhuma tag ainda. Crie no site." Sobem os ids selecionados em `tagIds`/`objetivoIds`.

**D8 - Lembretes no mobile.** Após criar ou editar com horário/lembretes, o formulário avisa o `LembretesViewModel`/agendador existente (`mobile-lembretes-habitos`) para reagendar, sem lógica nova de agendamento aqui.

**D9 - Dirty-check no mobile.** Reaproveita o critério de conjunto de `formularioAlterado` (dias, tags, objetivos e lembretes sem ordem); a confirmação de descarte é uma folha inferior ("Descartar alterações?"), conforme a decisão da change `habito-drawer-dirty-check`.

**D10 - Horário no mobile.** O mobile aceita só horas de 00:00 a 23:59; a web confere apenas o formato `HH:MM` (o `<input type="time">` já limita o valor). A diferença é intencional e não muda o que o servidor recebe.

## Risks / Trade-offs

- [Conflito em `HabitoDrawer.tsx` com `habito-drawer-dirty-check`] → aplicar esta change depois; as duas mexem em trechos diferentes (rodapé vs. corpo e submit).
- [Escopo mobile grande para uma issue P2/M] → tasks em grupos independentes (API, domínio, VM, tela); a web fecha primeiro e pode ser entregue sozinha se o mobile atrasar.
- [Regras duplicadas em TS e Kotlin] → teste de contrato nos limites (D5); mudar uma regra exige mexer nos dois lados.
- [`aria-invalid` no `fieldset` de dias tem suporte irregular entre leitores] → manter também a mensagem com `aria-describedby` no primeiro atalho.
- [Chip e teclado no mobile] → o chip fica na barra fixa, acima da área do teclado; testar com teclado aberto.

## Open Questions

- Texto exato do estado vazio dos seletores de tag/objetivo no celular (não muda specs nem tasks).
