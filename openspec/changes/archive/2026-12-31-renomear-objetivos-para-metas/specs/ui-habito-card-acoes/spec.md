# Spec Delta

## MODIFIED Requirements

### Requirement: Selo de métrica no card
O card de um hábito `METRICA` MUST NOT exibir "✓ Feito hoje" nem a borda esquerda verde. Quando houver lançamento hoje (valor > 0), MUST exibir no início da linha de meta o selo de estado da métrica: "Parcial", "Alvo batido" ou "Superou +N". Com valor 0, não exibe selo. A regra de sequência não muda.

#### Scenario: Lançamento parcial
- **GIVEN** um hábito `METRICA` com valor 12 e meta 20
- **THEN** o card mostra "Parcial" e não mostra "✓ Feito hoje"
