## MODIFIED Requirements

### Requirement: Cálculo da razão e do desvio
Para cada recorte, `razao` MUST ser a soma dos minutos reais dividida pela soma dos minutos planejados das amostras do recorte, arredondada a 2 casas (half-up). O tempo real de cada amostra MUST descontar as pausas da execução. `desvioMedioMinutos` MUST ser a média de |real − planejado| por amostra, arredondada a 1 casa.

#### Scenario: Razão ponderada
- **GIVEN** amostras (planejado → real) 30→45, 60→60, 60→90, 30→30, 120→150
- **WHEN** o usuário consulta a calibração
- **THEN** `geral.razao = 1.25` (375 ÷ 300) e `geral.desvioMedioMinutos = 15.0`

#### Scenario: Pausa não infla o tempo real
- **GIVEN** um bloco de 60 min com 70 min de relógio e 10 min de pausa
- **WHEN** o usuário consulta a calibração
- **THEN** a amostra entra com 60 min reais
