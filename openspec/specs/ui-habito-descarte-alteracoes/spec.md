# ui-habito-descarte-alteracoes Specification

## Purpose

Definir quando o formulário web de hábito conta como alterado, como o drawer sinaliza isso e como pede confirmação antes de descartar.

## Requirements

### Requirement: Alteração independe da ordem
O formulário MUST considerar-se alterado somente quando o conjunto de valores difere do último estado carregado ou salvo. Dias da semana, tags, objetivos e antecedências de lembrete MUST ser comparados como conjuntos, sem depender da ordem de seleção.

#### Scenario: Desmarcar e remarcar o mesmo dia
- **GIVEN** um hábito aberto para edição, sem alterações
- **WHEN** o usuário desmarca Seg e marca Seg de novo
- **THEN** o formulário não está alterado

#### Scenario: Tags na ordem inversa
- **WHEN** a seleção de tags fica com os mesmos ids em outra ordem
- **THEN** o formulário não está alterado

#### Scenario: Adicionar e remover a mesma tag
- **WHEN** o usuário adiciona uma tag e a remove em seguida
- **THEN** o formulário não está alterado

#### Scenario: Alteração real
- **WHEN** o usuário muda o título
- **THEN** o formulário está alterado

### Requirement: Indicador e Salvar condicionado
Ao editar um hábito, o rodapé do drawer MUST mostrar "Alterações não salvas" enquanto o formulário estiver alterado e MUST manter **Salvar** desabilitado enquanto não estiver. Ao criar, **Criar hábito** MUST continuar habilitado.

#### Scenario: Sem alteração
- **GIVEN** um hábito aberto para edição, sem alterações
- **THEN** o indicador não aparece e Salvar está desabilitado

#### Scenario: Com alteração
- **WHEN** o usuário muda o título
- **THEN** o indicador aparece e Salvar está habilitado

#### Scenario: Após salvar
- **WHEN** o usuário salva com sucesso
- **THEN** o indicador some e Salvar volta a ficar desabilitado

### Requirement: Confirmação de descarte no rodapé
Fechar o drawer (botão Fechar/Cancelar, X, Esc ou clique fora) com o formulário alterado MUST trocar as ações do rodapé por "Descartar?" com **Descartar** e **Continuar editando**, sem diálogo modal. Sem alteração, o drawer MUST fechar direto.

#### Scenario: Fechar sem alteração depois de desmarcar e remarcar
- **GIVEN** Seg desmarcado e marcado de novo
- **WHEN** o usuário fecha o drawer
- **THEN** o drawer fecha sem pedir confirmação

#### Scenario: Fechar com alteração
- **GIVEN** o título alterado
- **WHEN** o usuário clica em Fechar
- **THEN** o rodapé mostra Descartar e Continuar editando e o drawer segue aberto

#### Scenario: Continuar editando
- **GIVEN** a confirmação no rodapé aberta
- **WHEN** o usuário clica em Continuar editando
- **THEN** o rodapé volta ao normal e as alterações permanecem

#### Scenario: Descartar
- **GIVEN** a confirmação no rodapé aberta
- **WHEN** o usuário clica em Descartar
- **THEN** o drawer fecha sem salvar

#### Scenario: Fechar duas vezes seguidas
- **GIVEN** a confirmação no rodapé aberta
- **WHEN** o usuário aciona fechar de novo (X ou Esc)
- **THEN** continua uma única confirmação

### Requirement: Sem confirmação em hábito excluído ou salvando
Em hábito excluído o drawer MUST fechar direto, sem indicador nem confirmação. Enquanto salva, a confirmação MUST NOT abrir.

#### Scenario: Hábito excluído
- **GIVEN** um hábito excluído aberto
- **WHEN** o usuário fecha o drawer
- **THEN** fecha sem confirmação e sem indicador

#### Scenario: Fechar enquanto salva
- **GIVEN** um salvamento em andamento
- **WHEN** o usuário aciona fechar
- **THEN** nenhuma confirmação adicional aparece
