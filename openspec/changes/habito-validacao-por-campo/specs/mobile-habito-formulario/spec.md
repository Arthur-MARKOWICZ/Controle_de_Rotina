# Spec Delta

## Purpose
Definir como o app Android cria e edita hábitos, com validação por campo e um chip de pendências que leva ao próximo erro.

## ADDED Requirements

### Requirement: Abrir o formulário de hábito
A aba Hábitos MUST oferecer uma ação "Novo hábito" que abre o formulário em tela cheia, e cada hábito listado MUST abrir o mesmo formulário preenchido para edição. Voltar com alterações MUST pedir confirmação de descarte; sem alterações MUST sair direto.

#### Scenario: Criar
- **WHEN** o usuário toca em "Novo hábito"
- **THEN** o formulário abre vazio, tipo "Por tempo", duração 30 e nenhum dia

#### Scenario: Editar
- **WHEN** o usuário toca em um hábito
- **THEN** o formulário abre com os dados dele e o tipo não pode ser trocado

#### Scenario: Voltar sem mexer
- **GIVEN** formulário aberto sem alterações
- **WHEN** o usuário volta
- **THEN** a tela fecha sem confirmação

### Requirement: Campos do formulário
O formulário MUST ter título, descrição opcional, tipo (por tempo ou por quantidade), duração em minutos (por tempo) ou unidade e meta diária (por quantidade), dias da semana com os atalhos "Todos os dias", "Dias úteis" e "Fins de semana" mais "Limpar", horário preferencial opcional, lembretes (na hora, 5 e 10 minutos antes, ativos só com horário), tags e objetivos.

#### Scenario: Tipo por quantidade
- **WHEN** o usuário escolhe "Por quantidade"
- **THEN** aparecem unidade e meta e some a duração

#### Scenario: Limpar horário limpa lembretes
- **GIVEN** horário e lembretes marcados
- **WHEN** o usuário limpa o horário
- **THEN** os lembretes são removidos e um aviso informa isso

### Requirement: Validação por campo
Ao salvar, cada campo inválido MUST mostrar a mensagem abaixo dele e ficar marcado como erro, com as mesmas regras e textos do formulário web: título obrigatório até 120 caracteres; descrição até 2000; duração mínima 15 e múltipla de 15; unidade obrigatória até 30; meta de 1 a 100000; ao menos um dia; horário em HH:MM. Nada MUST ser enviado enquanto houver erro. A mensagem de um campo MUST sumir quando ele é editado.

#### Scenario: Vários erros
- **GIVEN** título vazio, duração 20 e nenhum dia
- **WHEN** o usuário toca em salvar
- **THEN** os três campos mostram a mensagem e nada é enviado

#### Scenario: Corrigir um
- **GIVEN** erros em título e duração
- **WHEN** o usuário digita um título
- **THEN** só o erro do título some

#### Scenario: Tipo muda a validação
- **GIVEN** o tipo "Por quantidade" com unidade vazia
- **WHEN** o usuário toca em salvar
- **THEN** a unidade mostra erro e a duração não é validada

### Requirement: Chip de pendências
Com erro de validação, o formulário MUST mostrar no topo, fixo ao rolar, um chip "N pendências". Tocá-lo MUST rolar até o próximo campo com erro, em ciclo, e dar foco a ele. O número MUST diminuir conforme os erros são corrigidos e o chip MUST sumir ao chegar a zero. O chip MUST ter descrição de acessibilidade com a contagem.

#### Scenario: Chip aparece e navega
- **GIVEN** três campos com erro, o último fora da tela
- **WHEN** o usuário toca no chip duas vezes
- **THEN** o segundo e depois o terceiro erro ficam visíveis e focados

#### Scenario: Chip some
- **GIVEN** um único erro
- **WHEN** o usuário corrige o campo
- **THEN** o chip desaparece

### Requirement: Foco e rolagem no primeiro erro
Ao salvar com erro, o formulário MUST rolar até o primeiro campo inválido na ordem da tela e dar foco a ele.

#### Scenario: Primeiro erro fora da tela
- **GIVEN** formulário rolado para o fim e título vazio
- **WHEN** o usuário salva
- **THEN** a tela volta ao título e o foco está nele

### Requirement: Erro do servidor separado
Falha de rede ou resposta de erro do servidor ao salvar MUST aparecer numa mensagem própria perto do botão salvar, sem marcar campo nem contar no chip, e os dados digitados MUST ser mantidos.

#### Scenario: Sem conexão
- **GIVEN** formulário válido e sem rede
- **WHEN** o usuário salva
- **THEN** aparece a mensagem de falta de conexão, nenhum campo fica com erro e o texto digitado continua

### Requirement: Salvar e excluir
Salvar válido em criação MUST criar o hábito ativo e voltar à lista, que MUST ser recarregada; o hábito aparece nela quando hoje é um dos seus dias, pois a aba Hábitos lista só os hábitos do dia. Em edição MUST atualizar. Excluir MUST pedir confirmação e remover o hábito. Duplo toque em salvar MUST enviar uma única vez.

#### Scenario: Criar válido
- **GIVEN** formulário válido com hoje entre os dias
- **WHEN** o usuário salva
- **THEN** o hábito é criado, a tela volta à lista recarregada e ele aparece

#### Scenario: Criar sem hoje entre os dias
- **GIVEN** formulário válido sem hoje entre os dias
- **WHEN** o usuário salva
- **THEN** o hábito é criado, a lista é recarregada e ele não aparece nela até um dos seus dias

#### Scenario: Duplo toque
- **WHEN** o usuário toca duas vezes em salvar
- **THEN** só uma requisição é enviada
