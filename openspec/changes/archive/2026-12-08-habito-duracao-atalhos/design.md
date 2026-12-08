# Design

## Context

- `HabitoCampos.tsx:226-246` renderiza o `input number` ligado a `values.duracaoMinutos` (`number | ''`). `validarHabitoForm` (`habitoForm.ts:122-130`) já cobre vazio, não inteiro, < 15 e não múltiplo de 15; nada muda aí.
- `formatarCapacidadeMinutos` (`planner/data.ts:30`) devolve "1h 30min".
- Chips existentes (`.habito-atalho`, `.habito-dia-chip` em `habitos.css`) já definem a linguagem visual.

## Goals / Non-Goals

**Goals:** um toque para 15/30/45/60/90; liberdade via "Outro"; total legível; teclado.
**Non-Goals:** mudar a regra de 15 em 15; chips na meta de métrica; mobile; mudar API.

## Decisions

1. **Estado "Outro" local ao componente**, não em `HabitoFormValues`: `outroAberto` começa `true` se o valor inicial não está na lista. O formulário continua guardando só `duracaoMinutos`. Alternativa descartada: campo novo no form (duplica fonte de verdade).
2. **Chip ativo** = valor na lista e `outroAberto` falso. Digitar 60 em "Outro" mantém "Outro" aberto (sem pulo de foco/layout enquanto digita).
3. **Reuso do `.habito-dia-chip`/`.habito-atalho` como base** de estilo, com `<button type="button" aria-pressed>` dentro de `role="group"` rotulado "Duração"; classe nova só para o campo "Outro" estreito.
4. **Foco/erros**: `id="habito-duracao"` fica no campo "Outro" quando aberto, senão no primeiro chip, para o resumo de erros da #126 conseguir focar; `aria-describedby` aponta para `habito-duracao-erro`.
5. **Formato do total**: reaproveita `formatarCapacidadeMinutos` ("1h 30min"). Pressuposto: a issue escreve "1 h 30 min", mas mudar o formatador afetaria 5 usos no calendário; reabrir se quiser o espaço.
6. Total some quando o valor é inválido; o erro do campo toma o lugar.

## Risks / Trade-offs

- "Outro" ainda aceita 20 → erro só no submit, como hoje (e como o resumo da #126 mostrará). Validar ao sair do campo fica fora de escopo.
- Conflito de merge em `HabitoCampos.tsx` com a #126 → aplicar depois dela.
