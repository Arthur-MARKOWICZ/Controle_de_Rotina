# Design

## Context

- O Histórico soma tarefas, blocos, minutos e XP, mas não compara com o que foi planejado: "semana cumprida" é regra nova.
- `ObjetivoProgressoService` calcula minutos concluídos sobre o conjunto **atual** de itens. Desvincular, pausar ou cancelar um item reduz o total. `ObjetivoEvolucaoService` dá o mesmo total distribuído por dia.
- As horas de um objetivo mudam por conclusão de bloco, edição de tarefa, vínculo de item e webhook do GitHub.
- Ao aceitar uma proposta, o plano aprovado antigo continua `APROVADO` com versão menor, e os blocos concluídos são copiados para o novo, com a execução reatribuída.
- Jobs existentes usam `PostgresAdvisoryLock`, `Clock` e `try/catch` por usuário (`ResumoEmailJob`). O banco é PostgreSQL 16.

## Goals / Non-Goals

**Goals:** ver `specs/`; reusar o cálculo de progresso e evolução já existente, sem segunda regra de horas.

**Non-Goals:** concessão em tempo real, limites configuráveis, ferramenta no MCP, tabela de semanas.

## Decisions

1. **Marco gravado, em tabela própria** (`V50__create_marco.sql`): `id`, `usuario_id`, `tipo` (`SEMANAS_CUMPRIDAS`, `HORAS_OBJETIVO`), `objetivo_id` (nulo em semanas), `limite` (semanas ou horas), `alcancado_em date`, `created_at`. FKs com `ON DELETE CASCADE`; `CHECK` exige objetivo só em `HORAS_OBJETIVO`. Recalcular a cada leitura foi descartado: o total pode cair e o marco sumiria. Usar `xp_evento` também: exige quantidade positiva e somaria XP.
2. **Unicidade no banco**: `UNIQUE NULLS NOT DISTINCT (usuario_id, tipo, objetivo_id, limite)`, com `INSERT ... ON CONFLICT DO NOTHING`. Sem `NULLS NOT DISTINCT`, os marcos de semanas (objetivo nulo) poderiam duplicar. É a garantia do critério de aceite; o lock do job só evita trabalho repetido.
3. **Job diário** `MarcoJob`, 04:00 BRT, depois da limpeza de tokens (03:30) e antes do planejamento (06:00). Chave de lock `419_218_009`. Uma transação por usuário, com falha isolada e log sem conteúdo do usuário. Conceder em cada escrita foi descartado: são vários caminhos e bastaria esquecer um. Conceder no `GET` também: leitura que grava. Custo aceito: o marco aparece até um dia depois.
4. **Sem carga inicial separada**: cada rodada avalia todo o histórico, então a primeira já reconhece o passado, e uma rodada perdida se corrige na seguinte.
5. **Semana cumprida calculada na leitura** por um único serviço, usado pelo job e pelo endpoint. Uma consulta agrega, por data, os minutos planejados e os concluídos (`StatusExecucao.CONCLUIDO`) do plano `APROVADO` de maior versão; o agrupamento por semana e a regra ficam em uma classe pura. A comparação é inteira (`concluidos * 100 >= planejados * 80`). Vale a conclusão em qualquer dia, então um bloco concluído com atraso pode completar uma semana passada.
6. **Horas em dois passos**: `calcularLote` para todos os objetivos do usuário, em qualquer status, e a evolução só para os que passaram de um limite ainda não concedido, para achar o dia. Evita montar a curva de todos todo dia.
7. **Dois endpoints** em `/historico`: `/marcos` (usado nas três visões) e `/semanas-cumpridas` (só na visão Marcos, consulta mais cara). A lista não é paginada: são no máximo 5 marcos de semanas e 4 por objetivo. O título do objetivo vem do cadastro atual, em uma consulta só. O filtro por período é feito no cliente.
8. **Front**: `HistoricoPage` carrega os marcos uma vez por montagem. `VisaoHistorico` ganha `marcos`; os efeitos de período não rodam nessa visão. Em `PeriodoNav`, os passos viram opcionais, sem mudar o Calendário. Componentes novos em `src/marco/`: linha do resumo, lista (com limite opcional) e faixa. Tipos vêm do `schema.d.ts` gerado.
9. **Visual**: só tokens existentes. Semana cumprida usa `--accent` preenchido; não cumprida, só contorno. O laranja continua exclusivo do XP. A faixa é decorativa para leitor de tela, com tabela `visually-hidden` equivalente, como em `GraficoXpSemana`.

```
Dia / Semana                         Marcos
+-----------------------------+      +-----------------------------+
| resumo (4 métricas)         |      | 12 semanas cumpridas        |
| 12 semanas · marco de 27/12 |      | [#][ ][#][#] ... 26 semanas |
+-----------------------------+      +-----------------------------+
| XP por dia                  |      | 27/12/2026  12 semanas      |
| Seu ritmo real              |      | 23/12/2026  50h em Inglês   |
| Marcos (5 recentes)         |      | ...lista completa           |
|   Ver todos ------------------->   |                             |
+-----------------------------+      +-----------------------------+
```

## Risks / Trade-offs

- [Quem só usa itens avulsos nunca cumpre semana] → aceito: o plano é o centro do produto, e os marcos de horas continuam valendo.
- [Tarefa finalizada pela edição, sem concluir o bloco, não conta como minuto concluído] → aceito na primeira versão; é a mesma base de "blocos concluídos" do Histórico.
- [A faixa é recalculada e o marco não: replanejar o passado pode deixar menos semanas cumpridas do que o marco indica] → aceito; o marco registra o que foi alcançado.
- [Vincular um projeto já concluído pode render vários marcos de uma vez] → aceito; não há recompensa a explorar, e as datas são as reais.
- [O job percorre todos os usuários e todo o histórico deles] → aceitável no volume atual; marcar com `shortcut:` e paginar quando a rodada passar de alguns minutos.
- [Página mais longa em Dia e Semana] → no máximo 5 linhas, e nada quando não há marco.

## Migration Plan

Migração aditiva. Os marcos aparecem depois da primeira rodada das 04:00. Rollback pela imagem anterior: a tabela fica sem uso, e a primeira rodada após voltar recupera o que faltou.
