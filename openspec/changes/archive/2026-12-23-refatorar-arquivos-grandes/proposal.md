# Proposal

## Why

Cinco arquivos de tela e serviço têm entre 683 e 975 linhas e misturam responsabilidades, o que torna revisão e teste difíceis (issue #213).

## What Changes

Refatoração sem mudança de comportamento, em um PR com um commit por arquivo (decisão do usuário; a issue pedia um PR por arquivo), nesta ordem:

| Arquivo | Linhas hoje |
|---|---|
| `CapacidadePage.tsx` | 975 |
| `usePlanoDoDia.ts` | 932 |
| `ExecucaoService.java` | 695 |
| `TarefaService.java` | 694 |
| `TarefaDrawer.tsx` | 683 |

Meta (assumida, a issue não dá número): nenhum arquivo resultante acima de 500 linhas.

Fora do escopo: corrigir bugs encontrados no caminho (abrir issue), mudar API, contrato, banco, CSS ou textos, quebrar arquivos de teste, e o N+1 da #235.

## Capabilities

### New Capabilities

Nenhuma.

### Modified Capabilities

Nenhuma. Nenhum comportamento muda, por isso a change usa `skip_specs`.

## Impact

- Só código interno do front (`capacidade/`, `home/`, `tarefa/`) e do backend (`execucao/service/`, `tarefa/service/`).
- Assinaturas públicas preservadas: exports dos componentes, retorno de `usePlanoDoDia`, métodos e construtores dos dois services.
- Conflito possível com a `infra-ci-observabilidade` (#214, formatação Java): quem entrar depois rebaseia.
