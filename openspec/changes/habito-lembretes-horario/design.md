# Design

## Context

- Persistência de dias já usa `@ElementCollection` EAGER em `habito_dia_semana` (PK composta, `ON DELETE CASCADE`). Última migration é V35.
- `AtualizarHabitoRequest` tem desserializador próprio com flags `*Presente` para distinguir omitido de nulo/vazio (`horarioPreferencial`, `tagIds`, `objetivoIds`).
- Erros 400 de hábito são subclasses de `ErrorResponseException` em `shared/exception`, com `title` fixo.
- O mockup escolhido está em `.ui-opcoes/habito-lembretes.html` (opção 5).

## Goals / Non-Goals

**Goals:**
- Guardar e expor as antecedências {0,5,10} por hábito, com regras de consistência no servidor.
- Formulário que mostre a hora real de cada aviso.

**Non-Goals:**
- Disparar notificações (H-03) e minutos livres.
- Persistir "lembretes ligados/desligados" separado da lista.

## Decisions

1. **Tabela `habito_lembrete(habito_id, minutos_antes)`**, PK composta, `CHECK minutos_antes IN (0,5,10)`, FK com `ON DELETE CASCADE`. Mapeada como `@ElementCollection` EAGER de `Set<Integer>`, igual a `diasSemana`. Alternativa: coluna `smallint[]` ou bitmask no `habito`; descartadas por fugir do padrão e dificultar consulta pela H-03.
2. **Tipo no contrato: lista de inteiros**, validada no service contra {0,5,10}. Enum Java não serve bem, pois `0` não é nome natural no JSON. Valor inválido gera `AntecedenciaLembreteInvalidaException` (400, `title` "Antecedência de lembrete inválida"). Alternativa: `@Pattern`/Bean Validation, que daria o `title` genérico e não o específico exigido.
3. **Lembrete sem horário gera `LembreteSemHorarioException`** (400, `title` "Lembrete exige horário preferencial"). A checagem roda no service sobre o estado *resultante* (horário após aplicar o PATCH), então cobre criação, atualização e a combinação "limpar horário + enviar lembretes".
4. **Atualização:** `lembretesMinutosAntesPresente` (padrão `*Presente`) no desserializador. Ordem no service: (a) calcula horário resultante; (b) se o horário fica nulo e `lembretesPresente` com lista não vazia, 400; (c) se o horário fica nulo, esvazia os lembretes mesmo sem o campo; (d) se `lembretesPresente`, substitui; (e) valida valores. Isso fecha a regra "apagar o horário apaga os lembretes" no servidor, sem depender da UI.
5. **Dedup:** o DTO recebe `Set<Integer>`/lista e o service converte para `Set`; a PK também protege.
6. **Resposta:** `lembretesMinutosAntes` sempre presente (lista, ordenada crescente), nunca nula. Aplica-se a `HabitoResponse`, `HabitoDoDiaResponse` e `HabitoExport`. Atenção: `HabitoDoDiaResponse` hoje é montado a partir do `Habito`; o `EAGER` evita N+1 extra no carregamento.
7. **Switch derivado no front:** `ligado = lembretes.length > 0`, sem campo novo no estado nem no contrato. Ligar chama o mesmo `onChange` com `[0]`; desligar com `[]`. Alternativa de booleano persistido descartada: duplicaria o dado e criaria estado inconsistente.
8. **Hora calculada:** função pura em `habitoForm.ts` (`horaDoLembrete(horario, minutos)`) que devolve `{ hora, diaAnterior }` usando minutos do dia módulo 1440. Testável sem DOM e reaproveitável pelo mobile na H-03.
9. **Bloco desabilitado sem horário** (em vez de oculto), reaproveitando `fieldset disabled` como já faz `HabitoCampos` com `desabilitado`. O critério da issue #122 muda; registrar na própria issue ao fechar o PR.
10. **Aviso ao limpar:** ao acionar "Limpar horário" com lembretes marcados, o estado já zera os lembretes e mostra um texto `role="status"`. Sem modal, pois a ação só altera o formulário e é reversível até salvar.

11. **Mobile só lê o campo.** `HabitoDoDia` ganha `lembretesMinutosAntes: List<Int> = emptyList()`, com valor padrão como os demais campos opcionais, para não quebrar contra servidor antigo. `HabitoResumo` (plano) não muda: o disparo da H-03 parte de `/habitos/do-dia`. O `ContratoModelosTest` já compara os campos do modelo com o schema `HabitoDoDiaResponse`, então o campo novo precisa existir nos dois lados.

## Risks / Trade-offs

- [Contrato `openapi.json` e Kotlin] novo campo de resposta pode quebrar a validação dos modelos do mobile → regenerar o contrato e rodar a validação Kotlin; campo é aditivo.
- [H-03 poderá precisar de fuso] o horário é `TIME` sem fuso → fora desta change; apenas expor os dados como estão.
- [Cruzar meia-noite] lembrete de 10 min para horário 00:05 cai no dia anterior → a UI sinaliza; o disparo correto é responsabilidade da H-03.
- [Export LGPD] esquecer o campo no export seria omissão de dado do titular → tarefa e cenário dedicados.

## Migration Plan

- `V36__habito_lembrete.sql` cria a tabela vazia; hábitos existentes ficam com lista vazia, sem backfill.
- Rollback: remover a tabela e o campo; nada depende dela antes da H-03.
