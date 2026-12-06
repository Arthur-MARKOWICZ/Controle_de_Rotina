# Proposal

## Why

O hábito só tem `horarioPreferencial`, descrito na UI como "dica visual no plano". Não existe dado que diga *quando avisar* o usuário. Sem ele, a H-03 (disparo no celular) não tem o que agendar. Esta change cria o dado e o controle no formulário (issue #122, sub-issue H-02 da #120).

## What Changes

- Novo dado do hábito: `lembretesMinutosAntes`, subconjunto de {0, 5, 10} (minutos antes do `horarioPreferencial`). Tabela `habito_lembrete`, migration `V36`.
- Regras: lembrete exige `horarioPreferencial`; valor fora de {0,5,10} é rejeitado; duplicados colapsam; limpar o horário apaga os lembretes; hábitos antigos ficam com lista vazia. Vale para hábitos `TEMPO` e `METRICA`.
- API: `lembretesMinutosAntes` em criar, atualizar (omitido mantém, `[]` remove), `HabitoResponse`, `HabitoDoDiaResponse` e no export LGPD.
- Web: bloco "Avisar no celular" no formulário (opção 5 do comparativo): switch derivado, três checkboxes com a hora calculada, bloco desabilitado sem horário, aviso ao limpar o horário. O hint do horário passa a "O app do celular avisa nesses momentos".
- Mobile (só leitura): o modelo `HabitoDoDia` do app Android (`mobile/shared`, Kotlin) passa a ler `lembretesMinutosAntes` (padrão lista vazia, servidor antigo continua válido), coberto pelo teste de contrato. Sem tela nem agendamento no app.
- Contrato: regenerar `contract/openapi.json` e os `schema.d.ts` do front e do MCP. Sem novo prefixo de controller, o proxy não muda.
- **Mudança em relação à issue #122:** o critério "sem horário o bloco fica oculto" vira "sem horário o bloco aparece desabilitado".
- Fora de escopo: o disparo da notificação no celular e qualquer tela de lembretes no app (H-03) e minutos livres.

## Capabilities

### New Capabilities
- `habito-lembrete`: lembretes do hábito (valores permitidos, dependência do horário, persistência e exposição na API e no export).
- `ui-habito-lembrete`: controle "Avisar no celular" no formulário de hábito.

### Modified Capabilities

(nenhuma: os specs existentes de hábito, `habito-metrica` e `habito-historico`, não mudam de requisito)

## Impact

- Backend: `Habito`, `HabitoService`, DTOs de hábito, `ExportResponse`, nova exceção em `shared/exception`, migration `V36`.
- Front: `HabitoCampos.tsx`, `habitoForm.ts`, `habitos.css`, tipos gerados.
- Contrato: `contract/openapi.json`, `schema.d.ts` (front e MCP). O CI falha se estiverem defasados.
- Mobile: `Modelos.kt` (`HabitoDoDia`) e `ContratoModelosTest`, validados contra o openapi.
