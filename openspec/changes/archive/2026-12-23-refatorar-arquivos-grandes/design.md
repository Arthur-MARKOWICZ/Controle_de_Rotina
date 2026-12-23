# Design

## Context

Ver proposal.md. Rede de segurança existente: suítes de `CapacidadePage`, `usePlanoDoDia` (2 arquivos) e `TarefaDrawer`, testes unitários e ITs dos dois services. Gates: front 91% linhas / 87% branches, backend 94% / 82%.

## Goals / Non-Goals

**Goals:** mover código para unidades menores com o mesmo comportamento, DOM, chamadas de API e transações.

**Non-Goals:** ver "Fora do escopo" em proposal.md; nenhuma lib nova (nem gerenciador de estado, nem cache de dados).

## Decisions

### Front: funções puras, depois hooks e componentes por responsabilidade

- **CapacidadePage**: helpers puros para `capacidade/rascunhoSemana.ts`; `DiaCapacidadeCard` e `ReservasDoDia` (substitui a IIFE no JSX) como componentes; `useReservasSemana` com o estado e os handlers de reserva. A carga inicial continua um único `Promise.all` na página, que entrega as reservas ao hook. O estado fica nos hooks, não nos cards, para não se perder em re-render ou skeleton.
- **usePlanoDoDia**: `useExecucoesDoDia` (iniciar, concluir, abortar, XP), `useBlocosDoPlano` (adicionar, remover, elegíveis) e `useCapacidadeDoDia` (passo inicial e ajuste de hoje). `usePlanoDoDia` compõe e devolve o mesmo objeto, pois `HomePage` e `BlocoExecucaoItem` dependem dele. Existe **um só** `requisicaoPlano`, criado no hook principal e passado aos demais; `pendentes` também fica no principal. A ordem dos `useEffect` é preservada.
- **TarefaDrawer**: `useTarefaFicha` (formulário, carga, snapshot, `alterado`), `useTarefaAcoes` (salvar, excluir, restaurar, desvincular, esperas), componentes `TarefaNota` e rodapé. `TarefaDrawerState` e `TarefasOutletContext` continuam exportados do mesmo módulo.

Alternativa descartada: Context ou reducer global. Muda como o estado flui, o que é mais que mover código.

### Backend: classes simples criadas no construtor do service

- **ExecucaoService**: a leitura (`listar`, `buscarAtiva`, mapeamento de itens) vai para `ExecucaoConsulta`. A regra `planoExecutavel` fica em um único lugar, usada pelos dois.
- **TarefaService**: a montagem de resposta e listagem (filtro de bloqueio, nomes, restantes, títulos de pais) vai para `TarefaLeitura`; a cascata pai/filho para `TarefaHierarquia`.

As novas classes são package-private, sem anotação Spring, instanciadas no construtor do service a partir das dependências que ele já recebe. `@Transactional` permanece nos métodos públicos do service, então a fronteira transacional não muda, e os testes que fazem `new TarefaService(...)` seguem intactos.

Alternativa descartada: novos `@Service`. Mudam os construtores, obrigam a mexer no setup de vários testes e enfraquecem a prova de que nada mudou.

### Prova de equivalência

Os testes existentes não são editados (nem setup, nem asserção). As unidades novas internas são cobertas pela interface pública original. Módulos de funções puras novos ganham teste direto no padrão 1+3+3 do AGENTS.md.

## Risks / Trade-offs

- [Closure de "Tentar de novo" passa a enxergar outro estado] → manter cada retry chamando a função do mesmo hook que a criou; não "corrigir" capturas antigas.
- [Contador de requisições duplicado deixa resposta velha sobrescrever a nova] → um único `ref`, coberto pelos testes de `usePlanoDoDia`.
- [Ramo sem cobertura muda sem ninguém ver] → olhar o relatório do arquivo antes de mover; onde faltar teste, escrever antes, contra o código antigo.
- [Meta de 500 linhas exigir abstração artificial] → parar na divisão natural e registrar o número no PR.

## Migration Plan

Um PR com cinco commits independentes; reverter um commit não afeta os outros. Sem passo de deploy.
