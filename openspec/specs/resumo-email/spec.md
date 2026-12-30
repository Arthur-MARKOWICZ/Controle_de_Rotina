# resumo-email Specification

## Purpose

Envia por e-mail, de manhã, o plano do dia e as tarefas atrasadas de quem optou por receber.

## Requirements

### Requirement: Opção desligada por padrão
O sistema SHALL enviar o resumo somente a quem o ligou. Contas novas e existentes MUST começar com a opção desligada. Ligar ou desligar exige estar autenticado e vale apenas para a própria conta.

#### Scenario: Conta sem escolha
- **WHEN** o horário do envio chega para uma conta que nunca ligou a opção
- **THEN** nenhum e-mail é enviado a ela

#### Scenario: Ligar e desligar
- **WHEN** o usuário autenticado altera a opção
- **THEN** a consulta da própria conta informa o novo valor, e repetir o mesmo valor não é erro

#### Scenario: Pedido inválido ou sem login
- **WHEN** o pedido não informa o valor ou não está autenticado
- **THEN** ele é recusado (400 ou 401) e nada muda

### Requirement: Troca de e-mail desliga o resumo
O sistema SHALL desligar o resumo quando o e-mail da conta mudar.

#### Scenario: E-mail alterado
- **WHEN** o usuário com o resumo ligado salva um e-mail diferente
- **THEN** a opção passa a desligada

#### Scenario: Outra alteração
- **WHEN** o usuário altera só o nome ou a senha
- **THEN** a opção não muda

### Requirement: Redefinição de senha desliga o resumo
O sistema SHALL desligar o resumo quando a senha da conta for redefinida pelo link enviado ao e-mail. A troca de senha feita com a sessão autenticada MUST NOT alterar a opção.

#### Scenario: Senha redefinida pelo link
- **WHEN** a senha de uma conta com o resumo ligado é redefinida pelo link
- **THEN** a opção passa a desligada

#### Scenario: Link inválido
- **WHEN** a redefinição é recusada
- **THEN** a opção não muda

### Requirement: Envio diário
O sistema SHALL enviar às 07:00 (America/Sao_Paulo), no máximo uma vez por dia civil, a data, os blocos do plano corrente em ordem (título e duração) e as tarefas atrasadas. O e-mail MUST indicar onde desligar o envio.

#### Scenario: Plano e atrasos
- **WHEN** há blocos hoje e tarefas atrasadas
- **THEN** o e-mail traz os dois

#### Scenario: Plano aguardando aprovação
- **WHEN** o plano de hoje ainda não foi aprovado
- **THEN** o e-mail informa que o plano aguarda aprovação

#### Scenario: Só um dos dois
- **WHEN** há atrasos sem blocos, ou blocos sem atrasos
- **THEN** o e-mail é enviado apenas com a parte existente

#### Scenario: Muitos atrasos
- **WHEN** há mais de 10 tarefas atrasadas
- **THEN** o e-mail lista as 10 de prazo mais antigo e informa quantas faltam

#### Scenario: Nada a informar
- **WHEN** não há blocos nem atrasos
- **THEN** nada é enviado

#### Scenario: Dados de outros e apagados
- **WHEN** o e-mail é montado
- **THEN** ele não contém tarefa de outro usuário, apagada ou concluída na lista de atrasos

#### Scenario: Título com HTML
- **WHEN** um título contém `<`, `>` ou `&`
- **THEN** o texto aparece literalmente

#### Scenario: Rodada repetida
- **WHEN** o envio roda de novo no mesmo dia ou em duas instâncias ao mesmo tempo
- **THEN** o usuário não recebe um segundo e-mail

### Requirement: Falha de envio isolada
Uma falha no resumo MUST NOT interromper a geração de planos, o processamento de atrasos nem o envio aos demais usuários, e MUST NOT registrar em log o conteúdo do e-mail. Um envio que falhou não é repetido no mesmo dia.

#### Scenario: Provedor recusa ou não responde
- **WHEN** o provedor de e-mail falha para um usuário
- **THEN** os demais recebem e o plano do dia permanece como estava

#### Scenario: Erro ao montar o resumo
- **WHEN** a leitura dos dados de um usuário falha
- **THEN** os demais continuam recebendo

#### Scenario: Servidor sem provedor de e-mail
- **WHEN** o horário chega em um servidor sem provedor configurado
- **THEN** nada é enviado e nada é marcado como enviado

### Requirement: Exportação da preferência
A exportação de dados da conta SHALL informar se o resumo por e-mail está ligado.

#### Scenario: Exportar
- **WHEN** o usuário exporta os dados
- **THEN** os dados da conta trazem a opção

### Requirement: Ligar o resumo exige e-mail confirmado
`PUT /me/resumo-email` com `ativo = true` em conta não confirmada MUST responder `409` com título "E-mail não confirmado" sem alterar a opção. Desligar MUST ser sempre permitido. Contas que já tinham o resumo ligado antes da verificação MUST continuar recebendo.

#### Scenario: Ligar sem confirmar
- **WHEN** uma conta não confirmada tenta ligar
- **THEN** recebe `409` e a opção continua desligada

#### Scenario: Ligar após confirmar
- **WHEN** uma conta confirmada liga
- **THEN** a opção passa a ligada

#### Scenario: Conta antiga com resumo ligado
- **GIVEN** uma conta existente, não confirmada, com o resumo ligado
- **WHEN** chega o horário do envio
- **THEN** o resumo é enviado, e ela pode desligá-lo
