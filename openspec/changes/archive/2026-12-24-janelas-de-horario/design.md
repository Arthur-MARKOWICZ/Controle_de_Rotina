## Context

- `CapacidadeResolvidaService` é o único ponto que resolve a capacidade do dia (plano, ajuste, calendário). `horas` é inteiro; `minutosDisponiveis()` é `horas*60 − minutosOcupados`.
- `MotorAlocacao` é puro, trabalha em minutos e devolve blocos ordenados (tarefa até 90 min, piso 30; hábito inteiro). Uma tarefa pode ter vários blocos no mesmo plano.
- `bloco_plano` não tem horário. O Google guarda só o total ocupado por dia.
- O feed iCal empilha blocos a partir de `inicioDia` (`IcalGerador`).

## Goals / Non-Goals

**Goals:** posicionar sem mudar a escolha de tarefas do motor; comportamento idêntico sem janelas.

**Non-Goals:** ver proposal. Também: o posicionamento não considera a hora atual (plano gerado à noite ainda usa a janela da manhã) e não cruza a meia-noite.

## Decisions

1. **Posicionar depois de alocar.** Uma função pura nova (`PosicionadorJanelas`) recebe janelas do dia, trechos já ocupados e blocos sem horário, e faz first-fit na ordem do plano. O `MotorAlocacao` só passa a receber uma capacidade menor. Alternativa (motor ciente de janelas) descartada: mudaria score, reservas e piso.
2. **Só posiciona quem não tem horário.** A mesma função serve geração, adição e remoção; horário atribuído nunca é recalculado, então aceitar "Dividir" não embaralha o resto.
3. **Persistir `hora_inicio time` (nulo) e `fora_janela boolean default false` em `bloco_plano`.** O booleano separa "não coube" de "sem janela/execução avulsa", mesmo que as janelas mudem depois. `podeDividir` é calculado na consulta do rascunho.
4. **Tabela `janela_horario(id, usuario_id, dia_semana, inicio, fim)`**, sem soft delete: o `PUT` apaga e regrava a semana em uma transação (com trava por usuário para dois `PUT` não se somarem). Alternativa (CRUD por item, como `capacidade_semanal`) daria quatro endpoints sem ganho.
5. **Capacidade no resolvedor.** Com janela e `horas` declarada: `semJanela = min(horas*60, somaJanelas)`, `disponivel = min(horas*60, max(0, somaJanelas − ocupadoBruto))`, `minutosOcupados = semJanela − disponivel`, `minutosForaDasJanelas = horas*60 − semJanela`. `minutosDisponiveis()` subtrai os dois campos. `ocupadoBruto` é o total medido na janela do Google, que pode não coincidir com as janelas do app (ver riscos).
6. **Divisão** grava no bloco original a primeira parte e cria blocos para as demais logo depois na `ordem` (deslocando os seguintes). Trava o plano para chamadas concorrentes. Só é permitida se todas as partes, inclusive a última, tiverem ≥ 30 min (logo, bloco < 60 min nunca divide).
7. **Contrato:** horários como string `HH:mm`; campos novos em resposta são aditivos, e o APK antigo ignora os desconhecidos (confirmar o `ignoreUnknownKeys` na tarefa 4.1).

## Risks / Trade-offs

- [Compromisso fora das janelas também consome espaço delas, pois não há intervalos guardados] → aceito pela privacidade; a redução aparece em texto.
- [Bloco pode cair em cima de um compromisso] → aceito nesta versão.
- [Total cabe na capacidade, mas fragmentado em janelas curtas] → aviso no bloco e "Dividir".

## Migration Plan

Migration `V45` só adiciona tabela e colunas; rollback do app é seguro com o schema novo.
