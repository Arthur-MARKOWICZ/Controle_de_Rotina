# Spec Delta

## ADDED Requirements

### Requirement: Nome do projeto na sugestão
Toda resposta de sugestão na listagem autenticada e no export LGPD MUST incluir `projetoNome` (nome atual do projeto ligado) junto de `projetoId`. Projeto apagado ou inacessível MUST NOT quebrar a listagem: `projetoNome` MUST ser string não vazia resolvida no momento da leitura (nome do projeto se existir; caso contrário um rótulo estável como "(projeto removido)").

#### Scenario: Listagem traz o nome
- **GIVEN** uma sugestão `PENDENTE` no projeto P com nome "TCC"
- **WHEN** o usuário chama `GET /integracoes/github/sugestoes`
- **THEN** o item inclui `projetoId` de P e `projetoNome` "TCC"

#### Scenario: Export traz o nome
- **GIVEN** o usuário tem uma sugestão (qualquer status) no projeto "App"
- **WHEN** exporta os dados
- **THEN** a sugestão no export inclui `projetoNome` "App"

#### Scenario: Projeto sumiu
- **GIVEN** uma sugestão cujo `projetoId` não existe mais para o usuário
- **WHEN** a listagem ou o export é gerado
- **THEN** a sugestão ainda aparece
- **AND** `projetoNome` é um rótulo estável não vazio indicando projeto ausente
