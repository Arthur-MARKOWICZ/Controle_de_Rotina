# ui-projeto-detalhe Specification

## Purpose
Definir a página de edição do projeto (`/projetos/:id`): ordem das seções, ciclo de vida, estados de carga e erro e proteção contra perda de alterações.

## Requirements

### Requirement: Ordem e cabeçalho
A página MUST usar o cabeçalho padrão de detalhe com "Voltar aos projetos" no topo, título, badge de status e os atalhos "Ver tarefas" e "Reservar tempo". Arquivar/Reativar MUST ficar no menu ⋯ ou numa zona de ciclo de vida, nunca no mesmo peso dos atalhos. As seções MUST aparecer na ordem: dados do projeto (nome, descrição, tags, objetivos), repositório do GitHub, esperas. A descrição MUST aparecer uma vez (no campo), e o subtítulo instrucional MUST NOT existir.

#### Scenario: Projeto ativo
- **WHEN** a página abre num projeto ativo
- **THEN** o formulário vem antes do GitHub e das esperas, e o menu ⋯ oferece "Arquivar"

#### Scenario: Projeto arquivado
- **WHEN** a página abre num projeto arquivado
- **THEN** o menu oferece "Reativar" e as esperas ficam somente leitura

### Requirement: Erro de carga sem formulário
Se o projeto não carregar, a página MUST mostrar o alerta com "Tentar de novo" e MUST NOT exibir o formulário nem o botão Salvar. O carregamento MUST usar um skeleton com o formato do hub.

#### Scenario: Falha ao carregar
- **WHEN** `buscarProjeto` falha
- **THEN** só o alerta e "Tentar de novo" aparecem, sem campos nem Salvar

#### Scenario: Tentar de novo
- **WHEN** o usuário aciona "Tentar de novo" e a carga dá certo
- **THEN** a página mostra o projeto normalmente

#### Scenario: Projeto de outro usuário ou inexistente
- **WHEN** a API responde 404
- **THEN** a página mostra "Projeto não encontrado" com link para a lista, sem formulário

### Requirement: Alterações não salvas
Com o formulário alterado e não salvo, a página MUST exibir "Alterações não salvas" e MUST pedir confirmação antes de sair da rota; sem alteração, MUST sair direto.

#### Scenario: Sair com alterações
- **GIVEN** o nome foi editado e não salvo
- **WHEN** o usuário aciona "Voltar aos projetos"
- **THEN** aparece a confirmação; cancelar mantém a página e as edições

#### Scenario: Salvar limpa o aviso
- **WHEN** o usuário salva com sucesso
- **THEN** o aviso some e sair não pede confirmação
