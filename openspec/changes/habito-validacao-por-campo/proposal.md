# Proposal

## Why

Issue #126 (H-06 da #120). O drawer web de hábito mostra só **um** alerta no fim do formulário (`primeiroErroHabito`); em tela pequena ele fica fora da vista, os campos não têm `aria-invalid`/`aria-describedby` e o leitor de tela não sabe qual campo falhou, embora `validarHabitoForm` já devolva erros por campo. O app mobile, por sua vez, não tem como criar nem editar hábito (só lista os do dia), então o mesmo problema precisa nascer resolvido quando o formulário existir.

## What Changes

- **Web (opção 2 do comparativo `.ui-opcoes/h06-validacao-por-campo.html`)**: ao salvar com erro, aparece uma faixa fixa no topo do drawer ("N campos precisam de atenção") com um item por campo, que foca o campo; cada campo mostra a própria mensagem, `aria-invalid` e `aria-describedby`. O foco vai ao primeiro campo inválido, o erro de um campo some quando ele é editado, e o alerta no fim do drawer fica só para erro do servidor (rede, 4xx/5xx).
- **Mobile**: novo formulário de criar/editar hábito (tela cheia) com título, tipo (por tempo / por quantidade), duração ou unidade e meta, dias da semana com atalhos, horário preferencial, lembretes, tags e objetivos; validação por campo (`isError` + `supportingText`), rolagem ao primeiro erro e **chip de pendências** fixo no topo ("N pendências"), que leva ao próximo erro (opção 3 do comparativo). Entrada pela aba Hábitos (criar) e pelo cartão do hábito (editar).
- **Mobile, dados**: `RotinaApi` ganha criar, atualizar, excluir e buscar hábito, e listar tags e objetivos para os seletores. As regras de validação são reimplementadas em Kotlin no `shared` e conferidas contra o `contract/openapi.json`.
- Mensagens de erro iguais nas duas plataformas (as de `habitoForm.ts`).

## Capabilities

### New Capabilities
- `ui-habito-validacao-campo`: como o formulário web de hábito mostra, anuncia e limpa erros de validação por campo.
- `mobile-habito-formulario`: criar e editar hábito no app Android, incluindo a validação por campo e o chip de pendências.

### Modified Capabilities
- `ui-habito-dias-semana`: o erro "Selecione pelo menos um dia" passa a ficar junto do campo de dias, não só no alerta do fim do drawer.

## Impact

- Web: `frontend/frontend-web/src/habito/validation/habitoForm.ts`, `HabitoCampos.tsx`, `HabitoDrawer.tsx` (+ testes) e `styles/habitos.css`. Sem mudança de API nem de proxy.
- Mobile: `mobile/shared` (`RotinaApi`, `Modelos.kt`, novo ViewModel e validação de hábito, `Navegacao.kt`, `HabitosTela.kt`, nova tela de formulário) e testes; `androidApp` só se a tela precisar de algo de plataforma. Piso do Kover só sobe.
- Contrato: nenhum DTO muda; os modelos Kotlin existentes são validados contra `contract/openapi.json`.
- Conflito de arquivos: a change `habito-drawer-dirty-check` (#125) também altera `HabitoDrawer.tsx`; aplicar esta depois dela.
