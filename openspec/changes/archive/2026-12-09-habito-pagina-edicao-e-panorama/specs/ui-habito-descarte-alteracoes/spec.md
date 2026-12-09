# Spec Delta

## MODIFIED Requirements

### Requirement: Alteração independe da ordem
Uma seção em edição na página do hábito, e o formulário do drawer de criação, MUST considerar-se alterados somente quando o conjunto de valores difere do último estado carregado ou salvo (no drawer de criação, do formulário vazio). Dias da semana, tags, objetivos e antecedências de lembrete MUST ser comparados como conjuntos, sem depender da ordem de seleção.

#### Scenario: Desmarcar e remarcar o mesmo dia
- **GIVEN** a seção Agenda em edição, sem alterações
- **WHEN** o usuário desmarca Seg e marca Seg de novo
- **THEN** a seção não está alterada

#### Scenario: Tags na ordem inversa
- **WHEN** a seleção de tags fica com os mesmos ids em outra ordem
- **THEN** a seção não está alterada

#### Scenario: Adicionar e remover a mesma tag
- **WHEN** o usuário adiciona uma tag e a remove em seguida
- **THEN** a seção não está alterada

#### Scenario: Alteração real
- **WHEN** o usuário muda o título
- **THEN** a seção está alterada

### Requirement: Confirmação de descarte no rodapé
Fechar o drawer de criação (botão Cancelar, X, Esc ou clique fora) com o formulário alterado MUST trocar as ações do rodapé por "Descartar?" com **Descartar** e **Continuar editando**, sem diálogo modal. Sem alteração, o drawer MUST fechar direto.

#### Scenario: Fechar sem alteração depois de desmarcar e remarcar
- **GIVEN** Seg marcado e desmarcado de novo no drawer de criação
- **WHEN** o usuário fecha o drawer
- **THEN** o drawer fecha sem pedir confirmação

#### Scenario: Fechar com alteração
- **GIVEN** o título preenchido
- **WHEN** o usuário clica em Cancelar
- **THEN** o rodapé mostra Descartar e Continuar editando e o drawer segue aberto

#### Scenario: Continuar editando
- **GIVEN** a confirmação no rodapé aberta
- **WHEN** o usuário clica em Continuar editando
- **THEN** o rodapé volta ao normal e as alterações permanecem

#### Scenario: Descartar
- **GIVEN** a confirmação no rodapé aberta
- **WHEN** o usuário clica em Descartar
- **THEN** o drawer fecha sem criar o hábito

#### Scenario: Fechar duas vezes seguidas
- **GIVEN** a confirmação no rodapé aberta
- **WHEN** o usuário aciona fechar de novo (X ou Esc)
- **THEN** continua uma única confirmação

## REMOVED Requirements

### Requirement: Indicador e Salvar condicionado
**Reason**: editar saiu do drawer; na página cada seção tem Salvar e Cancelar próprios e não há rodapé com indicador. A parte de criação é recriada abaixo.
**Migration**: ver `ui-habito-pagina` (Edição e salvamento por seção; Saída com alterações pendentes) e o requisito "Indicador no drawer de criação".

### Requirement: Sem confirmação em hábito excluído ou salvando
**Reason**: o drawer deixou de editar hábitos; a página de um hábito excluído não tem seção editável, então não há descarte a evitar. A parte "enquanto salva" é recriada abaixo, restrita ao drawer de criação.
**Migration**: ver `ui-habito-pagina` (hábito excluído em modo leitura) e o requisito adicionado abaixo.

## ADDED Requirements

### Requirement: Sem confirmação enquanto salva
Enquanto o drawer de criação envia o formulário, a confirmação de descarte MUST NOT abrir.

#### Scenario: Fechar enquanto salva
- **GIVEN** uma criação em andamento
- **WHEN** o usuário aciona fechar
- **THEN** nenhuma confirmação adicional aparece

### Requirement: Indicador no drawer de criação
No drawer de criação, o rodapé MUST mostrar "Alterações não salvas" enquanto o formulário diferir do vazio, e **Criar hábito** MUST permanecer habilitado.

#### Scenario: Criar sem alteração
- **GIVEN** o drawer "Novo hábito" recém-aberto
- **THEN** o indicador não aparece e Criar hábito está habilitado

#### Scenario: Criar com alteração
- **WHEN** o usuário muda o título
- **THEN** o indicador aparece e Criar hábito segue habilitado
