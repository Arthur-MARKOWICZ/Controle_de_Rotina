# ui-habito-duracao Specification

## Purpose
Definir como o formulário web de hábito por tempo deixa o usuário escolher a duração, com atalhos para valores comuns e um campo livre para os demais.

## Requirements

### Requirement: Atalhos de duração
O formulário de hábito "Por tempo" (criar e editar) MUST mostrar os chips 15, 30, 45, 60 e 90 minutos e o chip "Outro". Clicar num chip de valor MUST definir a duração com esse valor e marcá-lo como ativo. O formulário MUST mostrar o total legível da duração quando ela for válida.

#### Scenario: Escolher um atalho
- **WHEN** o usuário clica em "60"
- **THEN** o chip "60" fica ativo, o total mostra "1h" e salvar envia `duracaoMinutos: 60`

#### Scenario: Atalho fecha o campo Outro
- **GIVEN** o chip "Outro" ativo
- **WHEN** o usuário clica em "45"
- **THEN** o campo numérico some e a duração é 45

### Requirement: Outro valor de duração
O chip "Outro" MUST revelar um campo numérico em minutos. Ao abrir um hábito cuja duração não está na lista, "Outro" MUST vir ativo com esse valor. O campo MUST seguir a validação existente: obrigatório, inteiro, ≥ 15 e múltiplo de 15, com as mesmas mensagens.

#### Scenario: Editar hábito com valor fora da lista
- **GIVEN** um hábito de 75 minutos
- **WHEN** o usuário abre a edição
- **THEN** "Outro" está ativo, o campo mostra 75 e o total mostra "1h 15min"

#### Scenario: Valor inválido não é enviado
- **WHEN** o usuário digita 20 em "Outro" e salva
- **THEN** aparece "A duração deve ser no mínimo 15 minutos e múltiplo de 15." junto do campo, o total não aparece e nada é enviado

#### Scenario: Campo vazio
- **WHEN** o usuário limpa o campo "Outro" e salva
- **THEN** aparece "Informe a duração em minutos." e nada é enviado

### Requirement: Duração só em hábito por tempo
Hábito "Por quantidade" MUST NOT mostrar chips nem campo de duração.

#### Scenario: Tipo por quantidade
- **WHEN** o tipo é "Por quantidade"
- **THEN** a duração não aparece e a meta continua um campo numérico livre

### Requirement: Acessibilidade dos chips
Os chips MUST ser alcançáveis por Tab, acionáveis por Enter e Espaço, expor o estado ativo (`aria-pressed`) e ficar num grupo nomeado "Duração". Alvo de toque ≥ 44 px.

#### Scenario: Teclado
- **WHEN** o usuário foca o chip "30" e aperta Enter
- **THEN** a duração vira 30 e o chip fica `aria-pressed="true"`
