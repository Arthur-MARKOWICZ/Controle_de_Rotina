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

### Requirement: Motivo visível em cada bloco
Todo bloco do plano, em rascunho ou aprovado, MUST mostrar em texto o motivo registrado. O prazo MUST ser descrito em relação à data do plano, não a hoje. Sem motivo registrado, o bloco MUST dizer "Motivo não registrado".

#### Scenario: Prazo relativo ao dia do plano
- **WHEN** o plano é de 10/03, a tarefa é de prioridade alta com prazo em 12/03 e restavam 2h
- **THEN** o bloco mostra "Prazo 2 dias depois deste dia · prioridade alta · restavam 2h a planejar"

#### Scenario: Atrasada
- **WHEN** o motivo registra a tarefa como atrasada
- **THEN** o texto diz que ela estava atrasada

#### Scenario: Reserva de projeto
- **WHEN** a origem é reserva de projeto
- **THEN** o texto começa por "Reserva do projeto" com o nome do projeto

#### Scenario: Hábito, manual e avulso
- **WHEN** a origem é hábito do dia, adicionado ou iniciado fora do plano
- **THEN** o texto é, respectivamente, "Hábito de <dia da semana>", "Adicionado por você" ou "Iniciado fora do plano"

#### Scenario: Plano aprovado
- **WHEN** o plano já foi aprovado
- **THEN** os motivos continuam visíveis

#### Scenario: Plano antigo
- **WHEN** o bloco não tem motivo registrado
- **THEN** aparece "Motivo não registrado", sem texto inventado a partir dos dados atuais

### Requirement: Ações por item que não coube
Cada item que não coube MUST dizer o que ficou de fora e MUST ter um link para abrir a tarefa ou o hábito.

#### Scenario: Com prazo
- **WHEN** o item informa 45 minutos fora e prazo 12/03
- **THEN** o aviso mostra "45 min fora até o prazo 12/03" e o link abre o detalhe da tarefa

#### Scenario: Sem dados de saldo
- **WHEN** o item não informa minutos fora
- **THEN** o aviso mantém a duração e "não coube na capacidade", com o link

#### Scenario: Plano aprovado
- **WHEN** o plano aprovado tem item que não coube
- **THEN** o link aparece e o botão "Adicionar" não
