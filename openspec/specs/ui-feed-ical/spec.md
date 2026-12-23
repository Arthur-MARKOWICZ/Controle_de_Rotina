# ui-feed-ical Specification

## Purpose
Card em Perfil → Integrações para o usuário controlar o feed iCal: gerar e copiar a URL, definir o horário dos blocos e desativar.

## Requirements

### Requirement: Gerar e copiar a URL
A tela de integrações MUST mostrar o card "Calendário (iCal)". Ao gerar, MUST exibir a URL com botão de copiar e avisar que ela não será mostrada de novo e que quem a tiver vê o plano. O card MUST avisar que trocar ou redefinir a senha desativa o feed. Regenerar e desativar MUST pedir confirmação.

#### Scenario: Gerar
- **GIVEN** um feed inativo
- **WHEN** o usuário aciona "Gerar URL"
- **THEN** a URL aparece com o botão "Copiar" e o aviso

#### Scenario: Regenerar cancelado
- **GIVEN** um feed ativo
- **WHEN** o usuário aciona "Gerar nova URL" e cancela a confirmação
- **THEN** nenhuma chamada é feita e a URL atual continua válida

#### Scenario: Falha ao gerar
- **WHEN** a API responde erro ou HTML do proxy
- **THEN** o card mostra a mensagem de erro e não mostra URL

### Requirement: Horário opcional dos blocos
Com o feed ativo, o card MUST perguntar se o usuário quer definir um horário de início do dia. Campo vazio significa blocos como dia inteiro, e o card MUST dizer isso.

#### Scenario: Salvar horário
- **GIVEN** um feed ativo sem horário
- **WHEN** o usuário informa 09:00 e salva
- **THEN** o horário é gravado e a tela mostra 09:00

#### Scenario: Limpar horário
- **GIVEN** um feed com horário 09:00
- **WHEN** o usuário limpa o campo e salva
- **THEN** o feed volta a usar dia inteiro
