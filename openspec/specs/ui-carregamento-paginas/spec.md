# ui-carregamento-paginas Specification

## Purpose

Define como as telas do front são baixadas sob demanda: o que entra no carregamento inicial e o que o usuário vê durante a espera ou a falha do download.

## Requirements

### Requirement: Telas baixadas sob demanda
O front MUST baixar o código de uma tela ou drawer somente quando sua rota for aberta. O JavaScript inicial MUST NOT conter as telas além do login, e MUST ser menor que o de antes da mudança.

#### Scenario: Abrir o login
- **WHEN** um visitante sem sessão abre `/login`
- **THEN** o formulário aparece sem baixar o código de calendário, capacidade ou hábitos

#### Scenario: Primeira visita a uma tela
- **WHEN** o usuário navega para uma tela ainda não visitada
- **THEN** o código dela é baixado naquele momento e a tela é exibida

#### Scenario: Link direto
- **GIVEN** um usuário autenticado
- **WHEN** ele abre diretamente a URL de um drawer, como `/objetivos/nova`
- **THEN** a lista e o drawer são exibidos

### Requirement: Espera sem tela branca
Enquanto o código de uma tela é baixado, o front MUST exibir o `Skeleton`, anunciado como "Carregando…", e MUST manter o menu do app visível. Abrir um drawer MUST NOT substituir nem reiniciar a lista que está por baixo. A ficha de tarefa substitui a lista e conta como tela, não como drawer.

#### Scenario: Troca de rota lenta
- **WHEN** o usuário troca de rota e o código da tela ainda não chegou
- **THEN** o menu permanece e o conteúdo mostra o Skeleton

#### Scenario: Primeiro drawer sobre uma lista preenchida
- **GIVEN** uma lista com filtro aplicado
- **WHEN** o usuário abre o drawer pela primeira vez
- **THEN** a lista continua visível, com o mesmo filtro, até o drawer aparecer

#### Scenario: Primeira abertura da ficha de tarefa
- **WHEN** o usuário abre uma tarefa e o código da ficha ainda não chegou
- **THEN** é exibido o Skeleton, e ao terminar o foco está no título da ficha

#### Scenario: Tela pública
- **WHEN** um visitante abre `/privacidade` e o código ainda não chegou
- **THEN** é exibido o Skeleton

### Requirement: Falha ao baixar uma tela
Se o código de uma tela ou drawer não puder ser baixado, o front MUST exibir uma mensagem de erro com a ação "Recarregar" e MUST NOT ficar em branco nem recarregar sozinho.

#### Scenario: Arquivo removido por um deploy
- **GIVEN** uma aba aberta antes de um deploy
- **WHEN** o usuário navega para uma tela cujo arquivo não existe mais
- **THEN** aparece a mensagem de erro com "Recarregar", com o menu ainda visível

#### Scenario: Recarregar
- **WHEN** o usuário aciona "Recarregar"
- **THEN** a página é recarregada na mesma URL

#### Scenario: Sair da tela com erro
- **GIVEN** a mensagem de erro visível
- **WHEN** o usuário navega para uma tela já baixada
- **THEN** a tela é exibida normalmente, sem o erro

### Requirement: Foco após carregamento sob demanda
Na troca de rota, o foco MUST ir para o título da nova tela mesmo quando o código dela chega depois da navegação. O foco MUST NOT ser movido pelo carregamento de um drawer.

#### Scenario: Tela baixada depois da navegação
- **WHEN** o usuário navega para uma tela ainda não baixada
- **THEN** ao terminar o carregamento o foco está no título dela

#### Scenario: Usuário já saiu
- **GIVEN** uma tela ainda carregando
- **WHEN** o usuário navega para outra rota antes de ela chegar
- **THEN** o foco segue a rota atual
