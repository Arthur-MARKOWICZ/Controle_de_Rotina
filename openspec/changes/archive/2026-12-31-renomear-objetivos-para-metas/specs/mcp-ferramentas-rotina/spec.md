# Spec Delta

## ADDED Requirements

### Requirement: Metas nas descrições, nomes estáveis
Os títulos e as descrições das ferramentas do MCP MUST chamar o módulo de "meta". Os nomes das ferramentas (`list_objetivos`, `create_objetivo` e as demais) e dos campos (`objetivoIds`) MUST NOT mudar, para não quebrar agentes já configurados.

#### Scenario: Descrição usa meta
- **WHEN** o agente lista as ferramentas
- **THEN** `create_objetivo` tem a descrição "Cria uma meta."

#### Scenario: Nome antigo continua funcionando
- **GIVEN** um agente configurado antes da mudança
- **WHEN** chama `list_objetivos`
- **THEN** recebe as metas da conta, no mesmo formato de antes
