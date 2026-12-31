# ui-sessoes-ativas Specification

## Purpose
Permitir que o usuário veja, na web e no Android, as sessões web e Android abertas na conta e encerre uma ou todas as outras.

## ADDED Requirements

### Requirement: Lista de sessões na Segurança (web)
`/perfil/seguranca` MUST mostrar o card "Sessões ativas" abaixo de "Alterar senha". O card MUST listar as sessões web e Android ativas, com a atual primeiro, marcada "Este dispositivo" e "Ativa agora", sem botão de encerrar. Agentes MCP MUST NOT aparecer.

#### Scenario: Sessão atual em destaque
- **WHEN** o usuário abre `/perfil/seguranca`
- **THEN** a primeira sessão mostra "Este dispositivo" e "Ativa agora", sem "Encerrar"

#### Scenario: Só a sessão atual
- **GIVEN** não há outras sessões
- **THEN** o card mostra "Nenhuma outra sessão ativa." e não mostra "Encerrar todas as outras"

#### Scenario: Textos da lista e do atalho
- **WHEN** o usuário abre `/perfil` e `/perfil/seguranca`
- **THEN** o atalho "Segurança" diz "Alterar a senha e ver sessões ativas."
- **AND** a descrição da página é "Troque a senha e gerencie suas sessões ativas."
- **AND** cada sessão mostra o dispositivo (ou "Dispositivo não identificado"), "Entrou em dd/mm/aaaa, hh:mm" e, exceto a atual, "Última renovação"

### Requirement: Última renovação sem falsa precisão
"Última renovação" MUST mostrar "há menos de 15 min" abaixo de 15 minutos, "há X min" até 59 minutos, "há X h" até 23 horas e data e hora a partir de 24 horas.

#### Scenario: Renovação recente
- **GIVEN** uma sessão renovada há 6 minutos
- **THEN** mostra "Última renovação: há menos de 15 min"

### Requirement: Encerrar uma sessão
"Encerrar" MUST pedir confirmação com foco inicial em "Cancelar" e botão destrutivo "Encerrar sessão". A confirmação MUST avisar que o acesso termina em até 15 minutos. Em sucesso, o item MUST sumir, um toast (web) ou snackbar (Android) MUST dizer "Sessão encerrada." e o foco MUST ir para a próxima sessão ou para o título da seção. Sessão já encerrada MUST ser tratada como sucesso com "Essa sessão já estava encerrada.". Em erro, o item MUST permanecer e a mensagem MUST ser exibida.

#### Scenario: Cancelar
- **WHEN** o usuário cancela a confirmação
- **THEN** nada é encerrado e o foco volta ao botão "Encerrar"

#### Scenario: Sessão já encerrada
- **GIVEN** a sessão foi encerrada em outro lugar
- **WHEN** o usuário confirma "Encerrar sessão"
- **THEN** o item some e aparece "Essa sessão já estava encerrada."

### Requirement: Encerrar todas as outras
"Encerrar todas as outras" MUST aparecer só quando houver ao menos uma outra sessão. A confirmação MUST dizer que este dispositivo continua conectado, que o acesso termina em até 15 minutos e que os agentes MCP não são afetados. Na web, MUST ter o link "Gerenciar agentes MCP" para `/perfil/integracoes/mcp`. No Android, MUST dizer que os agentes MCP são gerenciados na versão web.

#### Scenario: Encerrar todas
- **WHEN** o usuário confirma
- **THEN** só a sessão atual permanece e aparece "As outras sessões foram encerradas."

### Requirement: Cards independentes e recarga após trocar a senha
A falha ao carregar as sessões MUST NOT impedir a troca de senha. Após trocar a senha com sucesso, a lista MUST ser recarregada.

#### Scenario: Falha na lista
- **GIVEN** a lista de sessões falha ao carregar
- **THEN** o card mostra o erro com "Tentar de novo" e o formulário de senha continua utilizável

### Requirement: Sessões no Perfil do Android
O Perfil do Android MUST ter a entrada "Sessões ativas", que abre uma tela com as mesmas regras e textos da web.

#### Scenario: Abrir sessões no Android
- **WHEN** o usuário abre Perfil e toca em "Sessões ativas"
- **THEN** vê a lista de sessões, com "Este dispositivo" primeiro
