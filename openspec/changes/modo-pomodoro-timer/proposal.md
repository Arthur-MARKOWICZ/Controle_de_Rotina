# Proposal

## Why

O timer da sessão conta o tempo, mas não sugere pausas (issue #241). Sem ciclos de foco e pausa, o usuário não tem um ritmo configurável e o XP pode contar tempo em que ele não estava executando.

## What Changes

- Persistir intervalos de pausa da execução no servidor (`execucao_pausa`, migração V47).
- Expor `POST /execucoes/{id}/pausar` e `POST /execucoes/{id}/retomar`, aditivos e autenticados.
- Incluir em `ExecucaoResponse` os campos `pausaAtiva`, `pausaIniciadaEm` e `segundosPausaAcumulados`, sempre presentes, para restaurar o estado após F5 ou outra aba.
- Encerrar pausa aberta ao concluir ou abortar; o tempo de pausa não entra no tempo executado.
- Descontar pausas no XP (`XpMotor.minutosEfetivos` e `ExecucaoConsulta.somarMinutosEfetivosConcluidos`), na calibração e nos minutos dedicados de hábito derivados do timer.
- Incluir as pausas no export LGPD.
- Na web, modo Pomodoro desligado por padrão, preferências no `localStorage`, controles com rótulo explícito de Pomodoro na barra de sessão ativa.
- Regenerar `contract/openapi.json` e os `schema.d.ts` gerados (web e MCP). Sem mudança de proxy: o prefixo `/execucoes` já existe.

Fora do escopo: alterar `HabitoCard.tsx`, `mobile/` ou o código de ferramentas do MCP; persistir preferências de Pomodoro no servidor; iniciar pausa automaticamente.

## Capabilities

### New Capabilities
- `execucao-pomodoro`: pausar e retomar o foco de uma execução em andamento, restaurar o estado e descontar pausas do tempo efetivo.
- `ui-pomodoro`: controles e ciclos foco/pausa na barra de sessão da web, desligados por padrão.

### Modified Capabilities
- `sessao-ativa`: `GET /execucoes/ativa` passa a devolver o estado de pausa da execução.
- `tarefa-sessao`: o tempo efetivo do caminho com timer desconta as pausas.
- `calibracao-estimativa`: o tempo real da amostra desconta as pausas.
- `ui-tarefa-sessao`: a barra global continua sendo a superfície da sessão e passa a hospedar o Pomodoro quando ligado.

## Impact

- Backend: pacote `execucao`, `XpMotor`, `CalibracaoCalculadora`/`HistoricoService`, `ExportResponse`, migração Flyway V47.
- Web: `SessaoAtivaContext`, `BlocoAtivo`, API de execução, preferências em `localStorage`.
- Contrato OpenAPI e tipos gerados. Clientes sem Pomodoro (mobile e MCP) ignoram campos novos e não chamam os endpoints novos.
