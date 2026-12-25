# Design

## Context

- O motor decide em `MotorAlocacao.alocarDia`: primeiro as fatias de reserva de projeto, depois a fila única por `ScoreV1` (prioridade, urgência do prazo em relação ao dia, bônus de atrasada, duração). Nada disso é guardado em `bloco_plano`.
- O front monta "prazo · prioridade" com os dados atuais da tarefa, relativo a hoje, só no rascunho (`mostrarJustificativa={ehRascunho}`).
- `plano.itens_nao_alocados` já é JSONB.
- Blocos nascem em: geração, adição manual, divisão, cópia na proposta, `TarefaSlotAvulsoService` e `HabitoSlotAvulsoService`.

## Goals / Non-Goals

**Goals:** texto que corresponde ao que o motor fez, inclusive semanas depois; uma única fonte do motivo.

**Non-Goals:** expor o score numérico; reconstruir motivo de planos antigos; mudar alocação.

## Decisions

1. **Gravar o motivo na geração, não recalcular no front.** Recalcular usa prazo, prioridade e status de agora e diverge da decisão. Recalcular no backend na leitura tem o mesmo problema.
2. **Uma coluna `bloco_plano.motivo JSONB` anulável** (`V49`), mapeada como o `itens_nao_alocados`: record `MotivoBloco(origem, prioridade, prazo, atrasada, saldoMinutos)`, com `origem` em `RESERVA_PROJETO | PRIORIDADE | HABITO | MANUAL | AVULSO`. Os demais campos são nulos fora de `RESERVA_PROJETO` e `PRIORIDADE`. Alternativa descartada: cinco colunas, sem consulta que as use.
3. **A API devolve dados estruturados; o texto é montado no front** (`justificativa.ts`), como já acontece com o prazo. O nome do projeto vem de `tarefa.projetoNome`.
4. **`ItemNaoAlocado` ganha `minutosFora` e `prazo` anuláveis.** JSONB antigo desserializa com nulos; sem migration de dados. `minutosFora` é o saldo que sobrou ao fim da janela gerada.
5. **Conflitos: só um link por item** para o detalhe, onde já se muda prazo e estimativa. As demais ações (remover menor prioridade, aumentar capacidade, manter, adicionar) já existem.
6. `saldoMinutos` é o saldo **antes** deste bloco, o valor que o motor passou a `minutosDoProximoBloco`.

## Risks / Trade-offs

- [O texto não explica por que não caiu num dia anterior] → o motivo descreve o que o motor considerou; explicar os dias anteriores exigiria guardar a simulação, inclusive de dias aprovados que não são regravados.
- [Projeto renomeado ou tarefa movida depois da geração muda o nome exibido na reserva] → aceito; o nome já aparece no bloco hoje.
- [Linha a mais por bloco pesa na tela] → reaproveitar `.plano-bloco-justificativa` (com `title`); o texto quebra linhas e, abaixo de 640px, as ações do bloco descem para uma linha própria.
- [Há mudanças não commitadas de `modo-foco-bloco-ativo` no mesmo front] → commitar antes de aplicar esta change.

## Migration Plan

Coluna anulável, sem backfill. Rollback: voltar a imagem; a coluna extra é ignorada.
