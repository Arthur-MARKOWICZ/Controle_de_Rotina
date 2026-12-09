# ui-habito-pos-criacao Specification

## Purpose

Definir o que o drawer web de hábito faz depois de criar um hábito, para o usuário ver que terminou e voltar à lista exatamente como estava.

## Requirements

### Requirement: Fechar após criar
Ao criar um hábito com sucesso, o drawer MUST mostrar o toast "Hábito criado" com a ação "Abrir", MUST fechar sem pedir confirmação de descarte e MUST NOT virar o modo de edição. O hábito criado MUST aparecer na lista.

#### Scenario: Criar fecha o drawer
- **GIVEN** o formulário "Novo hábito" válido
- **WHEN** o usuário clica em "Criar hábito" e o `POST` responde 2xx
- **THEN** o toast "Hábito criado" aparece e o drawer fecha
- **AND** o hábito criado aparece na lista

### Requirement: Preservar a URL da lista
Depois de criar, a lista MUST voltar com o mesmo `search` (filtro de tag, visão, página) de antes de abrir o drawer. A ação "Abrir" do toast MUST abrir a página do hábito em `/habitos/<id>` mantendo esse `search`.

#### Scenario: Filtro de tag mantido
- **GIVEN** a lista em `/habitos?tags=saude`
- **WHEN** o usuário cria um hábito
- **THEN** a URL ao fechar é `/habitos?tags=saude`

#### Scenario: Abrir mantém o filtro
- **WHEN** o usuário clica em "Abrir" no toast
- **THEN** a URL é `/habitos/<id>?tags=saude` e a página do hábito abre

### Requirement: Falha ao criar mantém o formulário
Se o `POST` falhar (409, 500 ou rede), o drawer MUST permanecer aberto em modo criar, com os valores digitados e a mensagem de erro, e MUST NOT mostrar o toast de sucesso. Enquanto o envio está em andamento, "Criar hábito" MUST ficar desabilitado, de modo que um duplo clique envie um único `POST`.

#### Scenario: 409 no POST
- **WHEN** o `POST` responde 409
- **THEN** o drawer segue aberto com os valores e a mensagem do erro

#### Scenario: Duplo clique
- **WHEN** o usuário clica duas vezes em "Criar hábito"
- **THEN** só um `POST` é enviado
