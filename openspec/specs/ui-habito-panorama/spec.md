# ui-habito-panorama Specification

## Purpose

Define a página de histórico que mostra ao usuário como ele está indo em todos os hábitos ativos, destacando o que precisa de atenção.

## Requirements

### Requirement: Página de histórico dos hábitos
O sistema MUST oferecer `/habitos/historico`, acessível a partir da lista de hábitos, que mostra o total de hábitos Em dia, Em atenção e Parados e uma linha por hábito, ordenada por risco. Cada linha MUST trazer o nome, a classificação em texto (não só cor) e uma explicação curta.

#### Scenario: Panorama com os três grupos
- **GIVEN** um hábito parado há 9 dias, um com queda de aderência e dois em dia
- **WHEN** o usuário abre `/habitos/historico`
- **THEN** vê os totais 2, 1 e 1 e as linhas na ordem Parado, Atenção, Em dia, com textos como "Parado há 9 dias · aderência 33%"

#### Scenario: Navegar para o hábito
- **WHEN** o usuário aciona "Ver" numa linha
- **THEN** abre `/habitos/:id` desse hábito

#### Scenario: Sem hábitos ativos
- **WHEN** o usuário não tem hábito ativo
- **THEN** a página mostra o estado vazio com a ação de criar hábito e nenhum total

### Requirement: Estados de carregamento e erro
A página MUST mostrar estado de carregamento e, em falha, mensagem de erro com "Tentar de novo", sem exibir dados antigos como atuais.

#### Scenario: Falha do servidor
- **GIVEN** `/habitos/panorama` responde 500
- **WHEN** o usuário abre a página
- **THEN** aparece "Não foi possível carregar o histórico dos hábitos." e o botão "Tentar de novo"

#### Scenario: Sessão expirada
- **GIVEN** o token expira durante a consulta
- **WHEN** a resposta é 401
- **THEN** o cliente renova a sessão e repete a consulta uma vez

#### Scenario: Resposta inválida do proxy
- **GIVEN** a consulta retorna HTML em vez de JSON
- **WHEN** a página carrega
- **THEN** mostra a mensagem de erro padrão, sem quebrar a tela

### Requirement: Acessibilidade do panorama
Totais e classificações MUST ser comunicados por texto e a lista MUST ser navegável por teclado, com foco visível em "Ver".

#### Scenario: Leitor de tela
- **WHEN** a página carrega
- **THEN** cada linha expõe nome, classificação e explicação como texto

#### Scenario: Navegação por teclado
- **WHEN** o usuário percorre a página com Tab
- **THEN** cada "Ver" recebe foco visível na ordem visual

#### Scenario: Classificação sem cor
- **WHEN** a cor não é percebida
- **THEN** o rótulo "Parado", "Atenção" ou "Em dia" continua presente em cada linha
