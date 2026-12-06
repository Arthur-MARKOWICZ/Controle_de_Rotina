# Spec Delta

## Purpose

Permitir que o hábito declare quando o usuário quer ser avisado em relação ao horário preferencial, com antecedências fixas, servindo de base para o disparo de notificações no celular.

## ADDED Requirements

### Requirement: Antecedências permitidas
O hábito MUST aceitar `lembretesMinutosAntes` contendo apenas os valores 0, 5 e 10. Valores repetidos MUST colapsar em um só. Omitir o campo na criação MUST resultar em lista vazia.

#### Scenario: Criar com lembretes
- **WHEN** o usuário cria um hábito com `horarioPreferencial` 07:00 e `lembretesMinutosAntes` [5, 10]
- **THEN** a resposta é 201 com `lembretesMinutosAntes` contendo 5 e 10
- **AND** o GET do hábito e o `/habitos/do-dia` devolvem os mesmos valores

#### Scenario: Valores duplicados
- **WHEN** o usuário envia `lembretesMinutosAntes` [5, 5]
- **THEN** o hábito guarda e devolve uma única antecedência 5

#### Scenario: Valor fora do conjunto
- **WHEN** o usuário envia `lembretesMinutosAntes` com 15, -1 ou 3
- **THEN** a resposta é 400 com `title` "Antecedência de lembrete inválida"
- **AND** nenhum hábito é criado nem alterado

### Requirement: Lembrete exige horário preferencial
O sistema MUST rejeitar `lembretesMinutosAntes` não vazio quando o hábito resultante não tem `horarioPreferencial`. A regra vale para os tipos `TEMPO` e `METRICA`.

#### Scenario: Lembrete sem horário na criação
- **WHEN** o usuário cria um hábito sem `horarioPreferencial` e com `lembretesMinutosAntes` [0]
- **THEN** a resposta é 400 com `title` "Lembrete exige horário preferencial"
- **AND** nenhum hábito é criado

#### Scenario: Lembrete em hábito de métrica
- **WHEN** o usuário cria um hábito `METRICA` com `horarioPreferencial` 20:00 e `lembretesMinutosAntes` [0, 10]
- **THEN** a resposta é 201 com os dois lembretes

#### Scenario: Atualizar lembretes em hábito sem horário
- **GIVEN** um hábito sem `horarioPreferencial`
- **WHEN** o usuário atualiza enviando `lembretesMinutosAntes` [5]
- **THEN** a resposta é 400 com `title` "Lembrete exige horário preferencial"
- **AND** o hábito permanece inalterado

### Requirement: Atualização dos lembretes
Na atualização, omitir `lembretesMinutosAntes` MUST manter os lembretes atuais, `[]` MUST removê-los e uma lista não vazia MUST substituí-los. Remover o `horarioPreferencial` MUST apagar todos os lembretes, mesmo que o campo `lembretesMinutosAntes` não seja enviado.

#### Scenario: Campo omitido mantém
- **GIVEN** um hábito com horário 07:00 e lembretes [0, 10]
- **WHEN** o usuário atualiza apenas o título
- **THEN** os lembretes continuam [0, 10]

#### Scenario: Lista vazia remove
- **GIVEN** um hábito com horário 07:00 e lembretes [0, 10]
- **WHEN** o usuário atualiza com `lembretesMinutosAntes` []
- **THEN** a resposta traz `lembretesMinutosAntes` vazio e o horário continua 07:00

#### Scenario: Limpar horário apaga lembretes
- **GIVEN** um hábito com horário 07:00 e lembretes [0, 10]
- **WHEN** o usuário atualiza com `horarioPreferencial` nulo e sem enviar `lembretesMinutosAntes`
- **THEN** a resposta traz `horarioPreferencial` nulo e `lembretesMinutosAntes` vazio

#### Scenario: Limpar horário e enviar lembretes
- **GIVEN** um hábito com horário 07:00
- **WHEN** o usuário atualiza com `horarioPreferencial` nulo e `lembretesMinutosAntes` [5]
- **THEN** a resposta é 400 com `title` "Lembrete exige horário preferencial"
- **AND** o horário e os lembretes originais permanecem

### Requirement: Isolamento e hábitos antigos
O sistema MUST restringir lembretes ao dono do hábito e MUST tratar hábitos criados antes desta funcionalidade como tendo lista vazia.

#### Scenario: Hábito de outro usuário
- **WHEN** um usuário atualiza os lembretes de um hábito de outro usuário
- **THEN** a resposta é 404
- **AND** os lembretes do hábito não mudam

#### Scenario: Hábito anterior à funcionalidade
- **GIVEN** um hábito criado antes da migration dos lembretes
- **WHEN** o usuário o consulta
- **THEN** `lembretesMinutosAntes` é uma lista vazia

#### Scenario: Hábito excluído
- **GIVEN** um hábito excluído
- **WHEN** o usuário tenta atualizar seus lembretes
- **THEN** a resposta é 404, igual aos demais campos do hábito

### Requirement: Leitura pelo app Android
O app Android MUST ler `lembretesMinutosAntes` de cada hábito em `/habitos/do-dia` e MUST tratar a ausência do campo (servidor anterior) como lista vazia. O app MUST NOT exibir tela de edição nem agendar avisos nesta change.

#### Scenario: Resposta com lembretes
- **WHEN** `/habitos/do-dia` devolve um hábito com `lembretesMinutosAntes` [0, 10]
- **THEN** o modelo do app expõe os valores 0 e 10

#### Scenario: Servidor sem o campo
- **WHEN** a resposta não traz `lembretesMinutosAntes`
- **THEN** o modelo do app expõe lista vazia e o parse não falha

### Requirement: Export da conta
O export de dados da conta MUST incluir `lembretesMinutosAntes` de cada hábito, e a exclusão da conta MUST remover os lembretes junto com o hábito.

#### Scenario: Export com lembretes
- **GIVEN** um hábito com lembretes [0, 5]
- **WHEN** o usuário exporta seus dados
- **THEN** o hábito no export traz `lembretesMinutosAntes` com 0 e 5
