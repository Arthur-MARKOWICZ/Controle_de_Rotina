# observabilidade-alertas Specification

## Purpose
Avisar quando a aplicação em produção falhar, com regras e painel versionados.

## Requirements

### Requirement: Alertas cobrem as falhas da aplicação
O sistema de monitoramento SHALL alertar quando a API estiver fora, houver 5xx persistente, a memória do backend ou do banco passar de 90% do limite por 10 minutos, ou um job/sincronização falhar. As regras específicas e o painel SHALL estar versionados em `infra/`.

#### Scenario: Backend derrubado
- **WHEN** o container do backend para na VPS
- **THEN** um alerta é enviado em poucos minutos

#### Scenario: Memória perto do limite
- **WHEN** a memória fica acima de 90% do limite por 10 minutos
- **THEN** o alerta dispara

#### Scenario: Pico curto de memória
- **WHEN** a memória passa de 90% por menos de 10 minutos
- **THEN** nenhum alerta dispara

### Requirement: Falha de job é contada
O backend SHALL expor no Prometheus um contador de falhas por job, presente com valor zero desde a subida.

#### Scenario: Falha tratada
- **WHEN** um job captura uma exceção e continua
- **THEN** o contador daquele job aumenta em 1 e os demais itens são processados

#### Scenario: Execução sem falhas
- **WHEN** um job termina sem erro
- **THEN** o contador não muda
