# Design

## Context

See proposal.md — Why. A execução hoje só tem `iniciadoEm`/`concluidoEm`; o timer da barra usa o relógio de parede. `HabitoCard` já usa o rótulo "Pausar sessão" para abortar, por isso o Pomodoro fica só na barra e com rótulos próprios. Clientes mobile/MCP não conhecem pausa.

## Goals / Non-Goals

**Goals:**
- Fonte de verdade da pausa no servidor, restaurável por `GET /execucoes/ativa`.
- Tempo efetivo, XP e calibração sem o intervalo pausado.
- Preferências de ciclo só no cliente, desligadas por padrão.

**Non-Goals:**
- Persistir configuração de Pomodoro no servidor.
- Alterar `HabitoCard.tsx`, mobile ou ferramentas MCP.
- Iniciar pausa automaticamente ao fim do foco.

## Decisions

### D1. Tabela `execucao_pausa` em vez de colunas na execução
Uma execução pode ter várias pausas. A tabela guarda `iniciado_em`/`encerrado_em`, com índice único parcial de no máximo uma pausa aberta por execução. FK para `execucao` com `ON DELETE CASCADE` para os ITs que fazem `delete from execucao` continuarem válidos; FK para `usuario` com `ON DELETE CASCADE` (V29).
*Alternativa:* colunas `pausa_iniciada_em` e `segundos_pausa` na execução — perde o histórico exigido pelo export LGPD.

### D2. Endpoints `POST /execucoes/{id}/pausar` e `/retomar`
Aditivos, mesmo prefixo já no proxy. Ownership via `findByIdAndUsuarioId` (404). Estados inválidos em 409, no padrão `ErrorResponseException` + ProblemDetail.
*Alternativa:* um único toggle — ambíguo para clientes e pior para testes de estado.

### D3. Campos sempre presentes em `ExecucaoResponse`
`pausaAtiva` (boolean), `pausaIniciadaEm` (`@Nullable`), `segundosPausaAcumulados` (int, só pausas encerradas; se houver pausa aberta, o cliente soma o intervalo corrente). Compatível com JSON antigo no front: campos ausentes equivalem a sem pausa.
*Alternativa:* objeto aninhado `pomodoro` — quebraria menos? Não: o contrato exige campos de resposta sempre presentes; objeto extra também mudaria o schema.

### D4. Desconto no cálculo, não no `iniciadoEm`
`XpMotor.minutosEfetivos` ganha sobrecarga com segundos de pausa. `ExecucaoConsulta`, calibração e `CumprimentoHabitoLinha.minutosDedicados` descontam pausas com `iniciado_em >= execucao.iniciadoEm`, para ignorar pausas de uma tentativa abortada e reiniciada.
Concluir/abortar fecha pausa aberta na mesma transação.

### D5. Front: preferências no `localStorage`, ciclo derivado do foco
Chave `controle-rotina:pomodoro`, no mesmo estilo de `themePreference`. O ciclo de foco usa o tempo efetivo (relógio − pausas). Progresso do ciclo (quantos focos fechados) fica em `localStorage` por `execucaoId`; se faltar, deriva do tempo de foco acumulado. Som opcional via Web Audio API, sem arquivo nem lib.

## Risks / Trade-offs

- [ITs antigos apagam `execucao` sem conhecer a tabela nova] → `ON DELETE CASCADE` em `execucao_id`.
- [Cliente antigo recebe campos extras] → JSON ignora desconhecidos; endpoints novos não são chamados.
- [Duas abas pausam ao mesmo tempo] → índice único parcial; a segunda recebe 409.
- [Pomodoro ligado só numa aba] → o estado de pausa vem do servidor; a outra aba vê o timer congelado pelos campos da sessão ativa.

## Migration Plan

V47 só cria tabela, índices e FKs. Deploy do backend antes do frontend. Rollback: reverter o front; a tabela pode ficar. Sem prefixo novo de API.
