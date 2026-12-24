# Tasks

## 1. Banco e domínio

- [x] 1.1 Criar migração `V47` com `execucao_pausa`, FKs em cascata, índices e unique parcial de pausa aberta; verificar que o Flyway aplica no IT
- [x] 1.2 Entidade, repositório e fechamento de pausa aberta; testes de persistência e de unique da pausa aberta

## 2. API, XP, calibração e LGPD

- [x] 2.1 `POST /execucoes/{id}/pausar` e `/retomar` com ownership, 401/404/409 e ProblemDetail; IT com regra 1+3+3
- [x] 2.2 Campos `pausaAtiva`, `pausaIniciadaEm` e `segundosPausaAcumulados` em `ExecucaoResponse` e em `GET /execucoes/ativa`; IT de restauração
- [x] 2.3 Concluir/abortar fecha pausa aberta; XP, soma da tarefa, calibração e minutos dedicados de hábito descontam pausas; testes de `XpMotor` e calibração
- [x] 2.4 Incluir pausas no `ExportResponse` e no seeder de exclusão/export; IT de export

## 3. Contrato

- [x] 3.1 Regenerar `contract/openapi.json` e `schema.d.ts` (web e MCP) e verificar `ContratoOpenApiIT`

## 4. Web

- [x] 4.1 Preferências Pomodoro no `localStorage` (desligado por padrão, limites) com testes 1+3+3
- [x] 4.2 API `pausarExecucao`/`retomarExecucao` e campos de pausa na sessão; testes da matriz de API
- [x] 4.3 Controles e ciclos na barra (`SessaoAtivaContext`/`BlocoAtivo`) com rótulos de Pomodoro; testes de fluxo, restauração e erro
- [x] 4.4 `npm run lint`, `npm run test:coverage` e `npm run build`

## 5. Fechamento

- [x] 5.1 `mvn test` e `spotless:check`/`spotbugs:check` no backend; cobertura não abaixo do gate
- [x] 5.2 `openspec validate modo-pomodoro-timer --strict`
