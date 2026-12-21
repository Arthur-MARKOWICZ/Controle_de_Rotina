# ui-plano-dia Specification

## Purpose
Definir o plano do dia (`/plano`) de modo que os blocos e a ação de aprovar apareçam logo, e que avisos e estados vazios tenham ação clara.

## Requirements

### Requirement: Resumo compacto e ação fixa
Abaixo das abas e dos dias, o plano MUST mostrar uma linha de resumo com a barra de capacidade e os avisos como chips (reservas, itens que não couberam, removidos na nova versão), antes da lista de blocos. A ação primária (Aprovar plano) e "Gerar nova versão" MUST ficar numa barra fixa no rodapé enquanto o plano é rascunho, mostrando "N blocos · tempo usado".

#### Scenario: Rascunho com blocos
- **WHEN** o plano de hoje é rascunho com 3 blocos
- **THEN** os blocos aparecem sem exigir rolagem e a barra fixa mostra "3 blocos" e o botão Aprovar plano

#### Scenario: Plano aprovado
- **WHEN** o plano já está aprovado
- **THEN** a barra fixa não aparece

#### Scenario: Aprovação em andamento
- **WHEN** o usuário aprova
- **THEN** o botão fica ocupado e desabilitado até a resposta; erro da API aparece como alerta e o plano não muda de estado

### Requirement: Avisos acionáveis
O aviso de conflito MUST abrir as opções (remover menor prioridade, aumentar capacidade, manter assim) a partir do chip. "Removidos na nova versão" MUST aparecer como chips que o usuário pode dispensar. O botão desabilitado "Nada para aprovar" MUST NOT existir: sem blocos, o plano MUST mostrar um estado vazio com as ações "Ajustar capacidade" e "Adicionar tarefa".

#### Scenario: Plano sem blocos
- **WHEN** nenhum bloco coube
- **THEN** aparece o estado vazio com "Ajustar capacidade" e "Adicionar tarefa", sem botão desabilitado

#### Scenario: Dispensar removidos
- **WHEN** o usuário dispensa um chip de removido
- **THEN** o chip some e o plano não muda

#### Scenario: Conflito
- **WHEN** há conflito e o usuário aciona o chip
- **THEN** as três opções aparecem e escolher "manter assim" dispensa o aviso

### Requirement: Abas e dias distintos
Plano/Hábitos MUST ser abas sublinhadas e os dias MUST ser chips, com aparências diferentes. O rótulo "Hábitos" MUST reservar a largura da contagem enquanto ela carrega. O skeleton e o alerta de erro da aba Hábitos MUST NOT aparecer juntos.

#### Scenario: Hábitos carregando
- **WHEN** a aba Hábitos ainda carrega
- **THEN** o rótulo não muda de largura quando a contagem chega

#### Scenario: Erro nos hábitos
- **WHEN** a carga dos hábitos falha
- **THEN** só o alerta aparece, sem skeleton
