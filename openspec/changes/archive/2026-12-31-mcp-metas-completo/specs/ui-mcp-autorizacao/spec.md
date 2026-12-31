# Spec Delta

## MODIFIED Requirements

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
