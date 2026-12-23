# ui-google-ocupacao Specification

## Purpose

Controle web do desconto de compromissos do Google e a explicação, no plano e no calendário, de por que a capacidade do dia diminuiu.

## Requirements

### Requirement: Card do Google ativa o desconto
Com conexão ativa, o card MUST oferecer "Descontar compromissos": sem permissão, um botão que leva ao consentimento; com permissão, os campos de início e fim e as ações salvar e desativar. Havendo janela guardada, "Desativar desconto" MUST aparecer mesmo sem permissão. O texto MUST dizer que o app lê os horários dos próximos 30 dias da agenda principal e guarda só o total por dia dentro da janela.

#### Scenario: Sem permissão
- **WHEN** o usuário clica em "Autorizar leitura da agenda"
- **THEN** o navegador vai para a URL de consentimento com o escopo de leitura

#### Scenario: Salvar a janela
- **WHEN** o usuário informa 18:00 e 23:00 e salva
- **THEN** o card mostra o desconto ativo com essa janela

#### Scenario: Janela inválida
- **WHEN** o fim não é depois do início
- **THEN** o campo mostra o erro e nenhuma chamada é feita

#### Scenario: Erro da API
- **WHEN** salvar ou desativar responde 409 ou 500
- **THEN** o card mostra a mensagem e mantém o estado anterior

### Requirement: Plano e calendário mostram o motivo
Quando `minutosOcupados` (tempo descontado, nunca maior que a capacidade declarada) for maior que zero em um dia com capacidade declarada, o plano do dia e o calendário MUST mostrar o tempo descontado e que veio de compromissos do Google, em texto e não só por cor.

#### Scenario: Dia com desconto
- **GIVEN** 60 minutos ocupados
- **THEN** a tela mostra "1h descontada por compromissos no Google"

#### Scenario: Dia inteiro tomado
- **GIVEN** capacidade disponível 0 por causa da ocupação
- **THEN** a tela explica o motivo e não pede para configurar a capacidade

#### Scenario: Sem desconto
- **GIVEN** `minutosOcupados` 0
- **THEN** nenhum aviso aparece
