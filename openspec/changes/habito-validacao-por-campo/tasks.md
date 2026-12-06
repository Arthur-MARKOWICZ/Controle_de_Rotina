# Tasks

## 1. Web: erros por campo

- [ ] 1.1 Criar `errosEmOrdem()` em `habitoForm.ts` e verificar com testes unitários (≥ 7): título vazio, título > 120, duração 20, duração vazia, METRICA sem unidade/meta (e sem erro de duração), nenhum dia, formulário válido → lista vazia; ordem igual à do formulário.
- [ ] 1.2 `HabitoCampos.tsx` recebe `erros`, mostra a mensagem abaixo de cada campo com `id`, `aria-invalid` e `aria-describedby` (dias no `fieldset` e no 1º atalho) e limpa só a chave editada via callback; verificar com `HabitoCampos.test.tsx` (≥ 7): válido sem mensagens, vários erros, corrigir um limpa só ele, METRICA troca os campos, `aria-invalid`/`aria-describedby` presentes, dias com mensagem junto do campo, atalho de dias limpa o erro de dias.
- [ ] 1.3 `HabitoDrawer.tsx`: guardar `errosCampo`, focar e rolar ao primeiro inválido, trocar o alerta final por erro só de servidor; verificar com `HabitoDrawer.test.tsx` (≥ 7): título vazio mostra "Informe o título." e `criarHabito` não é chamado, duração 20 mostra "múltiplo de 15", foco no título, 409 e 500 aparecem no alerta final e não nos campos, corrigir limpa o erro, salvar válido sem mensagens, hábito excluído sem erros.
- [ ] 1.4 Resumo sticky "N campos precisam de atenção" (`role="alert"`, itens que focam o campo, recolhido em tela estreita) em `HabitoDrawer.tsx` e `habitos.css`; verificar com testes (≥ 7: singular/plural, item foca o campo, some com o último erro, não repete anúncio nos campos) e no navegador embutido contra `.ui-opcoes/h06-validacao-por-campo.html` (opção 2), em largura desktop e mobile.
- [ ] 1.5 Atualizar a mensagem de dias do spec `ui-habito-dias-semana` na UI (junto dos dias) e confirmar que `habitoForm.test.ts` e os testes existentes seguem verdes.

## 2. Mobile: API e domínio

- [x] 2.1 `RotinaApi` ganha criar, atualizar, excluir e buscar hábito, `listarTags` e `listarObjetivos`, com modelos em `Modelos.kt`; verificar com `RotinaApiHabitoTest` (≥ 7: 2xx, 400, 401→refresh, 404, 409, 500/timeout, resposta malformada) e que os modelos passam no teste de contrato.
- [x] 2.2 `ValidacaoHabito` (regras e textos iguais à web) e `formularioAlterado` por conjunto; verificar com testes (≥ 7: válido, título vazio/longo, duração 20, METRICA sem unidade, meta 0 e 100001, nenhum dia, horário inválido, dias/tags em outra ordem não alteram) e com teste que compara os limites com `contract/openapi.json`.

## 3. Mobile: formulário

- [x] 3.1 `HabitoFormViewModel` com estado, erros por campo, chip (contagem e próximo erro em ciclo), erro de servidor separado, salvar com trava de duplo toque; verificar com testes (≥ 7: vários erros, corrigir um, tipo muda campos, 409/500/sem rede mantêm dados e não marcam campo, duplo toque envia uma vez, criar e editar).
- [x] 3.2 `Destino.HabitoForm` em `Navegacao.kt` e entrada em `HabitosTela` ("Novo hábito" e toque no hábito); verificar com teste de navegação (abrir, voltar, voltar com alteração pede confirmação).
- [ ] 3.3 `HabitoFormTela` em tela cheia com campos, atalhos de dias, lembretes, `isError`/`supportingText`, foco e rolagem ao primeiro erro; verificar com `:androidApp:compileDebugKotlin` e conferência manual no emulador ou aparelho contra a opção 3 do comparativo.
- [ ] 3.4 Chip de pendências fixo com `contentDescription` e `liveRegion`; verificar nos testes do ViewModel (contagem e ciclo) e conferência manual com teclado aberto.
- [ ] 3.5 Seletores de tag e objetivo em folha inferior e reagendamento de lembretes ao salvar; verificar com testes (≥ 7: lista vazia, seleção múltipla, tag removida no servidor, reagendar ao salvar) e conferência manual.

## 4. Fechamento

- [ ] 4.1 Rodar `npm run test:coverage` e `npm run build` no frontend e `./gradlew :shared:jvmTest :shared:koverVerifyJvm :androidApp:compileDebugKotlin` no mobile; elevar os pisos de cobertura se o medido subir (nunca baixar) e confirmar `tsc -b` com `vi.mocked`.
- [ ] 4.2 Marcar a issue #126 e `plans/ui/ui-habitos-correcoes.md` como atendidos e registrar no `design.md` da change `habito-drawer-dirty-check` que o mobile passou a existir.
