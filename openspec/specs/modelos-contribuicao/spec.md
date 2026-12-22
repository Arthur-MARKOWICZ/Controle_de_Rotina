# modelos-contribuicao Specification

## Purpose
Fazer issues e PRs chegarem com critérios de pronto.

## Requirements

### Requirement: Issues e PRs partem de um modelo
O repositório SHALL oferecer modelos de issue (feature e bug) que exigem critérios de aceite, e um checklist de PR cobrindo contrato, proxy, regra 1+3+3 e benchmark.

#### Scenario: Nova issue
- **WHEN** alguém abre uma issue pela interface do GitHub
- **THEN** escolhe feature ou bug e não envia sem critérios de aceite

#### Scenario: Novo PR
- **WHEN** um PR é aberto pela interface do GitHub
- **THEN** a descrição vem preenchida com o checklist
