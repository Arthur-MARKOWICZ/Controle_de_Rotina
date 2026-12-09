# ui-habito-pagina Specification

## Purpose

Define a página de edição de um hábito, que abre em leitura e permite editar e salvar cada seção separadamente, mantendo estado, pausa e exclusão visíveis.

## Requirements

### Requirement: Página do hábito em modo leitura
Ao abrir `/habitos/:id`, o sistema MUST exibir uma página (não um drawer) em modo leitura, com título, badge de status ("Ativo", "Pausado" ou "Excluído") e um cartão-resumo por seção: Como medir, Agenda, Lembretes e Descrição. Nenhum campo MUST estar editável até o usuário acionar "Editar" numa seção.

#### Scenario: Abrir hábito ativo
- **GIVEN** um hábito ativo, por tempo, de 30 min, de seg a sex às 07:30
- **WHEN** o usuário abre `/habitos/:id`
- **THEN** a página mostra o badge "Ativo" e os resumos "Por tempo · 30 min" e "seg a sex · 07:30", sem campos editáveis

#### Scenario: Hábito de outro usuário ou inexistente
- **WHEN** o usuário abre `/habitos/:id` de um hábito que não é dele ou não existe
- **THEN** a página mostra "Hábito não encontrado" e nenhuma seção

#### Scenario: Hábito excluído
- **GIVEN** um hábito excluído
- **WHEN** o usuário abre a página
- **THEN** o badge mostra "Excluído", nenhuma seção tem "Editar" e há a ação "Restaurar"

### Requirement: Edição e salvamento por seção
Cada seção MUST ter "Editar", que a abre com os campos atuais, e "Salvar"/"Cancelar" próprios. Salvar MUST enviar somente os campos da seção e atualizar o resumo sem recarregar a página. Cancelar MUST restaurar os valores sem tocar nas outras seções. Só uma seção MUST estar em edição por vez.

#### Scenario: Salvar a agenda
- **GIVEN** a seção Agenda em edição, com o horário mudado para 08:00
- **WHEN** o usuário aciona "Salvar agenda"
- **THEN** o resumo da Agenda mostra 08:00 e as demais seções permanecem inalteradas

#### Scenario: Cancelar a edição
- **GIVEN** a seção Agenda em edição com alterações
- **WHEN** o usuário aciona "Cancelar"
- **THEN** o resumo mostra os valores anteriores e nada é enviado ao servidor

#### Scenario: Abrir outra seção com alterações pendentes
- **GIVEN** a seção Agenda em edição com alterações não salvas
- **WHEN** o usuário aciona "Editar" em Lembretes
- **THEN** o sistema pede para salvar ou descartar a Agenda antes de abrir Lembretes

### Requirement: Validação e erros por seção
Erros de validação MUST aparecer junto ao campo da seção em edição e impedir o salvamento dessa seção, sem alterar as outras. Falha do servidor MUST manter a seção aberta com os valores digitados e mostrar a mensagem.

#### Scenario: Duração inválida
- **GIVEN** a seção Como medir em edição
- **WHEN** o usuário informa duração 0 e salva
- **THEN** o erro aparece no campo e a seção continua em edição, sem requisição enviada

#### Scenario: Servidor responde 400
- **WHEN** o servidor responde 400 ao salvar uma seção
- **THEN** a seção permanece aberta com os valores digitados e exibe o título do erro

#### Scenario: Falha de rede ao salvar
- **WHEN** o salvamento falha por rede ou timeout
- **THEN** a seção mostra "Não foi possível salvar o hábito." e os valores digitados são mantidos

### Requirement: Pausar e reativar no topo
A página MUST oferecer Pausar (hábito ativo) ou Reativar (hábito pausado) no cabeçalho, sem confirmação, atualizando o badge sem recarregar e sem alterar seções em edição. Pausar MUST ficar desabilitado com a dica "Finalize a sessão para pausar" quando há sessão ativa do hábito.

#### Scenario: Pausar com seção em edição
- **GIVEN** a seção Agenda em edição com alterações
- **WHEN** o usuário aciona Pausar
- **THEN** o badge passa a "Pausado" e as alterações digitadas permanecem

#### Scenario: Pausar hábito já pausado (409)
- **WHEN** o servidor responde 409 ao pausar
- **THEN** a mensagem do servidor é exibida e o badge não muda

#### Scenario: Sessão ativa
- **GIVEN** uma sessão ativa deste hábito
- **WHEN** a página é exibida
- **THEN** Pausar está desabilitado e mostra "Finalize a sessão para pausar"

### Requirement: Sequência, histórico e zona de risco na página
A página MUST mostrar a sequência atual e a melhor sequência, o histórico de 84 dias do hábito (conforme comportamento existente) e, ao fim, uma Zona de risco com "Excluir hábito". Excluir MUST pedir confirmação.

#### Scenario: Excluir hábito
- **WHEN** o usuário confirma "Excluir hábito"
- **THEN** o hábito é excluído e o usuário volta para `/habitos`

#### Scenario: Cancelar a exclusão
- **WHEN** o usuário cancela a confirmação
- **THEN** o hábito continua ativo e a página permanece

#### Scenario: Histórico com erro
- **GIVEN** a consulta do histórico responde 500
- **WHEN** a página carrega
- **THEN** a seção de histórico mostra o erro com "Tentar de novo" e as demais seções funcionam

### Requirement: Saída com alterações pendentes
Ao sair da página com uma seção alterada e não salva, o sistema MUST pedir confirmação para descartar. Sem alterações pendentes MUST sair direto.

#### Scenario: Voltar com alterações
- **GIVEN** uma seção alterada e não salva
- **WHEN** o usuário aciona "← Hábitos"
- **THEN** aparece "Descartar?" com "Continuar editando" e "Descartar"

#### Scenario: Voltar sem alterações
- **WHEN** o usuário aciona "← Hábitos" sem alterações
- **THEN** a lista de hábitos abre sem confirmação
