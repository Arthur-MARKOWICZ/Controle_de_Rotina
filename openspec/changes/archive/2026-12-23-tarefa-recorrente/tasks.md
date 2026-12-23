## 1. Banco e domínio

- [x] 1.1 Migração Flyway (próximo número livre) com as quatro colunas, FK e índice único em `recorrencia_anterior_id`
- [x] 1.2 Enum `Recorrencia`, campos na entidade `Tarefa` e cálculo da próxima data (BRT, dia âncora) com testes de `Clock` fixo: atraso, antecipado, 31/01→28/02→31/03, bissexto, 31/12→01/01

## 2. API

- [x] 2.1 Campos em `CriarTarefaRequest`, `AtualizarTarefaRequest` (presença de `recorrencia`, `proximaOcorrencia`) e `TarefaResponse`; atualizar os construtores existentes
- [x] 2.2 Validações 400 (sem prazo, subtarefa, `proximaOcorrencia` indevido) com ProblemDetail próprio
- [x] 2.3 `ExportResponse` com os campos de recorrência

## 3. Geração

- [x] 3.1 `TarefaRecorrenciaService.gerarProxima` (lock, idempotência, cópia de conteúdo, tags, subtarefas, projeto arquivado, eventos e proposta)
- [x] 3.2 Chamar em `TarefaService.atualizar` (finalizar e pular), `TarefaHierarquia` e nos dois pontos de `ExecucaoService`
- [x] 3.3 ITs: um por caminho de conclusão, incluindo webhook; duas conclusões, concorrência, sucessora excluída, bloqueada, outro usuário, encerrar/pular/excluir

## 4. Contrato

- [x] 4.1 Regenerar `openapi.json` e `schema.d.ts` (web e MCP); rodar o teste de contrato do mobile

## 5. Web

- [x] 5.1 Campo "Repetir" e caixa de subtarefas em "Edições avançadas", com validação de prazo, ocultos em subtarefa
- [x] 5.2 Indicação no card
- [x] 5.3 Diálogo de cancelamento (encerrar/pular/voltar) na ficha e em `PassoPendencias`
- [x] 5.4 Testes (regra 1+3+3) para formulário, diálogo e API; `npm run build`

## 6. Fechamento

- [x] 6.1 Suítes de backend, web e MCP com cobertura; subir limites se o piso subir
- [x] 6.2 Conferir na aplicação: criar semanal, concluir, ver a próxima; cancelar e pular
