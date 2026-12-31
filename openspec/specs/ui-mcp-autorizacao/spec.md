# ui-mcp-autorizacao Specification

## Purpose

Definir as telas do app que deixam o usuário configurar um agente MCP e autorizá-lo por código: receitas por agente, tela de autorização e lista de agentes conectados com revogação.

## Requirements

### Requirement: Tela de autorização por código
A rota `/mcp/autorizar` SHALL exigir login e, ao abrir com `?codigo=`, consultar o código e mostrar o rótulo do agente, o código conferível, a hora do pedido ("pedido às HH:mm", no fuso do navegador) e os botões "Autorizar" e "Negar". A tela MUST listar exatamente o que a allowlist do agente permite (ver, criar e editar tarefas; ver e ajustar a capacidade; gerar e aprovar o plano do dia; iniciar, concluir e abortar execuções; ver o histórico; ler o próprio perfil; ver, criar, editar, marcar, pausar e reativar hábitos; ver, criar, editar e promover itens de decidir; ver, criar, editar, arquivar e reativar projetos; ver, criar, editar, concluir, arquivar e reabrir metas, e registrar e corrigir avanços nelas; ver, criar e editar tags) e o que ela nega (excluir tarefas, hábitos, itens de decidir, projetos, metas, lançamentos de avanço ou tags, ressalvando a remoção de blocos do plano e das esperas ao arquivar projeto; alterar ou apagar a conta, criar issues no GitHub e outras integrações, autorizar ou revogar outros agentes). Sem `codigo`, MUST mostrar um campo para digitá-lo.

#### Scenario: Abrir com código válido
- **GIVEN** o usuário logado abre `/mcp/autorizar?codigo=WDJB-MJHT`
- **WHEN** a tela carrega
- **THEN** mostra "Linux, Cursor", o código `WDJB-MJHT` e os botões "Autorizar" e "Negar"

#### Scenario: Texto reflete a allowlist
- **WHEN** a tela mostra um código válido
- **THEN** a lista "pode" cita ver, criar e editar tarefas, capacidade, plano do dia, execuções, histórico, ler o perfil, hábitos, decidir, projetos, metas, registrar avanço em metas e tags
- **AND** a lista "não pode" cita excluir itens, alterar ou apagar a conta, criar issues no GitHub e outras integrações, e autorizar ou revogar agentes

#### Scenario: Hora do pedido
- **GIVEN** o código foi pedido às 15:00Z e o navegador está em UTC
- **WHEN** a tela mostra o código
- **THEN** exibe "pedido às 15:00"

#### Scenario: Autorizar
- **WHEN** o usuário clica "Autorizar"
- **THEN** a tela mostra "Agente autorizado. Pode voltar ao terminal." e o agente aparece na lista

#### Scenario: Negar
- **WHEN** o usuário clica "Negar"
- **THEN** a tela mostra "Autorização negada" e nenhum agente é adicionado à lista

#### Scenario: Digitar o código
- **GIVEN** a rota aberta sem `codigo`
- **WHEN** o usuário digita `wdjbmjht` e confirma
- **THEN** a tela consulta o código e mostra o mesmo conteúdo de um código válido

#### Scenario: Usuário deslogado
- **WHEN** alguém sem sessão abre `/mcp/autorizar?codigo=WDJB-MJHT`
- **THEN** é levado ao login e, depois de entrar, volta à tela com o código preservado

#### Scenario: Logout explícito não preserva retorno
- **GIVEN** o usuário logado em qualquer rota protegida
- **WHEN** clica em sair
- **THEN** é levado ao login sem destino de retorno, e ao entrar de novo vai para a página inicial e não para a rota em que estava

#### Scenario: Sessão expirada preserva retorno
- **GIVEN** a sessão expirou com o usuário numa rota protegida
- **WHEN** ele a abre ou a página tenta renovar sem sucesso
- **THEN** é levado ao login e, depois de entrar, volta à rota original

#### Scenario: Aprovar duas vezes seguidas
- **WHEN** o usuário clica "Autorizar" e a API responde `204` na segunda chamada idempotente
- **THEN** a tela mostra "Agente autorizado. Pode voltar ao terminal." e não "Código não encontrado"

### Requirement: Erros da tela de autorização
A tela SHALL mostrar mensagem própria para cada falha, sem esvaziar o campo de código nem ocultar o que já estava na tela: código inexistente ou expirado ("Código não encontrado ou expirado. Rode o comando de novo no terminal."), código já decidido ("Este código já foi usado.") e falha de rede ou resposta inválida ("Não foi possível falar com o servidor.").

#### Scenario: Código expirado
- **WHEN** a consulta responde `404`
- **THEN** a tela mostra "Código não encontrado ou expirado. Rode o comando de novo no terminal." e não mostra "Autorizar"

#### Scenario: Código inválido vindo da URL mantém o campo
- **WHEN** a tela abre com `?codigo=` inválido ou expirado e a consulta responde `404`
- **THEN** a tela mostra a mensagem de erro e o campo para digitar outro código, preenchido com o valor da URL

#### Scenario: Código já decidido
- **WHEN** aprovar responde `409`
- **THEN** a tela mostra "Este código já foi usado."

#### Scenario: Resposta do proxy em HTML
- **WHEN** a API devolve HTML em vez de JSON
- **THEN** a tela mostra "Não foi possível falar com o servidor." e não o texto de erro de parse

### Requirement: Lista de agentes conectados
A tela SHALL listar os agentes conectados com rótulo e último uso, cada um com botão "Revogar" que pede confirmação. Sem agentes, MUST mostrar o estado vazio "Nenhum agente conectado".

#### Scenario: Revogar com confirmação
- **GIVEN** o agente "Linux, Cursor" na lista
- **WHEN** o usuário clica "Revogar" e confirma
- **THEN** o agente some da lista

#### Scenario: Cancelar a revogação
- **WHEN** o usuário clica "Revogar" e cancela a confirmação
- **THEN** nenhuma chamada é feita e o agente continua na lista

#### Scenario: Lista vazia
- **GIVEN** nenhum agente conectado
- **WHEN** a tela carrega
- **THEN** mostra "Nenhum agente conectado"

#### Scenario: Falha ao revogar
- **WHEN** a revogação responde `404` ou `500`
- **THEN** a tela mostra o erro e mantém o agente na lista

### Requirement: Receitas por agente
A página Integrações SHALL ter uma entrada "Assistentes de IA (MCP)" que leva a `/perfil/integracoes/mcp`, com abas Cursor, Claude Code e Claude Desktop. Cada aba MUST mostrar a configuração pronta com a URL da API desta instância já preenchida, um campo para o caminho do clone do repositório que preenche o trecho, o botão "Copiar" e o comando `controle-rotina-login` para autorizar. O estado "N agentes conectados" MUST aparecer no topo.

#### Scenario: Trecho com a URL da instância
- **GIVEN** o app servido em `https://rotina.exemplo.com`
- **WHEN** o usuário abre a aba "Claude Code"
- **THEN** o trecho contém `CONTROLE_ROTINA_API_BASE_URL=https://rotina.exemplo.com`

#### Scenario: Caminho do clone
- **WHEN** o usuário digita `/home/ana/controle_rotina` no campo de caminho
- **THEN** o trecho passa a apontar para `/home/ana/controle_rotina/mcp/dist/index.js`

#### Scenario: Copiar
- **WHEN** o usuário clica "Copiar"
- **THEN** o trecho vai para a área de transferência e o botão confirma "Copiado"

#### Scenario: Troca de aba
- **WHEN** o usuário troca de "Cursor" para "Claude Desktop"
- **THEN** o trecho muda para o formato do host escolhido e o caminho digitado é mantido

#### Scenario: Área de transferência indisponível
- **WHEN** a cópia falha
- **THEN** o trecho continua selecionável e a tela avisa "Não foi possível copiar. Selecione e copie manualmente."

#### Scenario: Estado de conexão
- **GIVEN** dois agentes conectados
- **WHEN** a página carrega
- **THEN** o topo mostra "2 agentes conectados"
