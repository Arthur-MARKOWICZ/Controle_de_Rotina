# Spec Delta

## MODIFIED Requirements

### Requirement: Preservar a URL da lista
Depois de criar, a lista MUST voltar com o mesmo `search` (filtro de tag, visão, página) de antes de abrir o drawer. A ação "Abrir" do toast MUST abrir a página do hábito em `/habitos/<id>` mantendo esse `search`.

#### Scenario: Filtro de tag mantido
- **GIVEN** a lista em `/habitos?tags=saude`
- **WHEN** o usuário cria um hábito
- **THEN** a URL ao fechar é `/habitos?tags=saude`

#### Scenario: Abrir mantém o filtro
- **WHEN** o usuário clica em "Abrir" no toast
- **THEN** a URL é `/habitos/<id>?tags=saude` e a página do hábito abre
