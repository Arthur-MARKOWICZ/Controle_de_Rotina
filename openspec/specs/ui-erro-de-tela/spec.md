# ui-erro-de-tela Specification

## Purpose

Garante que um erro de renderização no front web fique contido, informado e registrado, sem deixar o usuário diante de uma tela branca.

## Requirements

### Requirement: Erro contido na tela
Um erro de renderização em uma tela ou drawer MUST exibir, no lugar dela, um alerta com a ação "Recarregar", mantendo o menu utilizável. O front MUST NOT recarregar sozinho.

#### Scenario: Tela quebra
- **GIVEN** um usuário autenticado
- **WHEN** a tela aberta lança um erro ao renderizar
- **THEN** o conteúdo mostra o alerta com "Recarregar" e os links do menu continuam funcionando

#### Scenario: Drawer quebra
- **WHEN** um drawer lança um erro sobre uma lista
- **THEN** a lista continua visível, com o mesmo estado, e o alerta aparece no lugar do drawer

#### Scenario: Recarregar
- **WHEN** o usuário aciona "Recarregar"
- **THEN** a página é recarregada na mesma URL

### Requirement: Trocar de rota limpa o erro
Ao mudar o caminho da URL, o front MUST descartar o erro exibido e tentar renderizar o destino. A troca de rota MUST NOT remontar telas que não estão em erro.

#### Scenario: Ir para outra tela
- **GIVEN** o alerta de erro visível
- **WHEN** o usuário navega para outra tela
- **THEN** ela aparece sem o alerta

#### Scenario: Mesma tela com outro parâmetro
- **GIVEN** um erro em `/perfil/integracoes/github`
- **WHEN** o usuário navega para `/perfil/integracoes/google`
- **THEN** a tela do Google é exibida sem o alerta

#### Scenario: Destino também quebra
- **WHEN** o destino também lança um erro
- **THEN** o alerta é exibido, sem tela branca e sem repetição infinita

### Requirement: Último recurso na raiz
Um erro de renderização fora de uma tela ou drawer (menu, barra superior, providers, login) MUST exibir um alerta com "Recarregar" no lugar do app, nunca uma tela branca nem a página de erro padrão do roteador.

#### Scenario: Erro no shell ou no login
- **WHEN** um componente fora das telas sob demanda lança um erro
- **THEN** aparece o alerta com "Recarregar"

#### Scenario: Erro num provider
- **WHEN** um provider global lança um erro ao renderizar
- **THEN** aparece o alerta com "Recarregar"

### Requirement: Registro do erro
Todo erro capturado MUST ser registrado no console do navegador com o erro original, a pilha de componentes e o caminho da URL, sem a query string.

#### Scenario: Registro
- **WHEN** um erro é capturado em `/redefinir-senha?token=abc`
- **THEN** o console recebe o erro, a pilha e `/redefinir-senha`, e o registro do app não inclui `token=abc`
