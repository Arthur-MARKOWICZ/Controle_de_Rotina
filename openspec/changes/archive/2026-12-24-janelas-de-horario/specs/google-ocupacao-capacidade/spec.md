## MODIFIED Requirements

### Requirement: Capacidade disponível desconta a ocupação
A capacidade disponível de um dia sem janela de horário MUST ser a declarada menos os minutos ocupados, nunca abaixo de zero; em dia com janela vale `janelas-horario`, e `minutosOcupados` é só o que a ocupação tirou além do limite das janelas. O `minutosOcupados` das respostas MUST ser o tempo de fato descontado: o ocupado na janela limitado à capacidade declarada, e 0 sem capacidade declarada. Geração do plano, ajuste do plano e calendário MUST usar o mesmo valor. Planos já gerados MUST NOT ser alterados pela leitura.

#### Scenario: Desconto parcial
- **GIVEN** 3h declaradas e 60 minutos ocupados
- **WHEN** o plano é gerado
- **THEN** os blocos somam no máximo 120 minutos

#### Scenario: Ocupação maior que a capacidade
- **GIVEN** 2h declaradas e 300 minutos ocupados
- **THEN** o dia não recebe blocos, a capacidade disponível é 0 e `minutosOcupados` é 120

#### Scenario: Sem desconto ativo ou conexão revogada
- **GIVEN** desconto desativado ou conexão `REVOGADA`
- **THEN** a capacidade disponível é igual à declarada

#### Scenario: Respostas informam o desconto
- **WHEN** o cliente chama `GET /capacidades/resolvida` ou o calendário
- **THEN** cada dia traz `minutosOcupados` (o tempo descontado) e a capacidade declarada continua inalterada

#### Scenario: Dia com janela de horário
- **GIVEN** 2h declaradas, janelas somando 5h e 60 minutos ocupados
- **THEN** a capacidade disponível é 120 e `minutosOcupados` é 0
