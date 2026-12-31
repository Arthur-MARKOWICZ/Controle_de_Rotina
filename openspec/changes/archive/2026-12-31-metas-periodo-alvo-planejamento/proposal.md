# Proposal

## Why

No começo do ano a pessoa quer registrar metas como "ler 12 livros em 2027" e saber se está no ritmo. Hoje uma meta só tem prazo e só mede minutos: não dá para dizer quando começa, contar livros ou quilômetros, nem criar várias de uma vez. Além disso, uma meta anual medida por hábito pode mostrar 100% no primeiro dia. Esta change cobre as issues #315 a #319.

## What Changes

**Período (#315)**
- Campo `inicio` opcional, que pode estar no passado. Início depois do prazo é recusado.
- Meta que ainda não começou mostra "Começa em..." e não conta progresso.
- Filtro por ano na lista, com opção própria para metas sem data.

**Alvo e lançamentos (#316)**
- Alvo opcional: valor inteiro e unidade ("12 livros").
- Lançamentos com data: registrar, corrigir e remover. Repetir a mesma requisição não duplica.
- Atingir o alvo não conclui a meta. Meta encerrada não aceita lançamento.
- Lançamentos entram na exportação e somem com a conta.

**Alvo somado de um hábito (#317)**
- O alvo tem uma fonte: lançamento manual ou um hábito de métrica vinculado.
- Com hábito, a meta soma o que ele registrou no período **desde o início da meta, mesmo antes do vínculo**, e usa a unidade dele. Sem início, conta desde o dia do vínculo.

**Avanço e ritmo (#318)**
- Com alvo: "5 de 12 livros". Com início e prazo, também o esperado até hoje e se está no ritmo, em texto.
- Sem alvo: o percentual passa a dizer "cumprido até hoje".
- A evolução usa a unidade do alvo quando ele existe.

**Planejar o ano (#319)**
- Fluxo de três passos em `/metas/planejar`: metas em lista (nome e, se quiser, alvo), período na linha do ano e hábito da semana.
- Cria todas de uma vez, já a partir do passo 1, ou nenhuma.
- O formulário simples continua disponível.

**Fora do escopo:** alvo decimal, metas no Android (o app só vincula hábitos a metas), subdivisão do alvo por mês, lançamento por foto ou importação, marcos por alvo e acesso do agente MCP (change `mcp-metas-completo`).

**Dependência:** `renomear-objetivos-para-metas` implementada e arquivada antes.

## Capabilities

### New Capabilities

- `objetivo-alvo`: alvo numérico da meta, suas fontes, lançamentos, avanço, ritmo e evolução na unidade do alvo.
- `objetivo-planejamento`: criação de várias metas numa operação só, com hábito vinculado ou novo.
- `ui-objetivo-alvo`: alvo, lançamentos, avanço e ritmo nas telas de metas.
- `ui-objetivo-planejamento`: fluxo de três passos para planejar as metas do ano.

### Modified Capabilities

- `objetivo`: campo `inicio`, validação do período, meta não iniciada, filtros por ano e sem data, janela do hábito limitada pelo início, e desvínculo recusado para o hábito que é fonte do alvo.
- `ui-objetivo`: início no formulário, no card e no detalhe; filtro por ano; texto "cumprido até hoje"; evolução em minutos só para meta sem alvo.
- `ui-pagina-detalhe`: a métrica-chave da meta passa a ser o avanço do alvo, quando houver.

## Impact

- **Banco:** migrations para `objetivo.inicio`, colunas do alvo em `objetivo` e tabela `objetivo_lancamento`.
- **Backend:** módulo `objetivo` (entidade, service, specs, progresso, evolução, controller e DTOs novos), `HabitoService` e `ObjetivoVinculoService` (vínculo aditivo e proteção da fonte), `HabitoMetricaDiaRepository` (somas em lote), `ExportService` e `ExportResponse`.
- **API:** campos novos em `/objetivos`; filtros `ano` e `semPeriodo`; `/objetivos/{id}/lancamentos`; `/objetivos/lote`; bloco `alvo` em `/objetivos/{id}/evolucao`. Só adições, sem quebra. O prefixo já está no proxy.
- **Contrato:** regenerar `openapi.json` e os `schema.d.ts` do web e do MCP.
- **Frontend web:** `objetivo/` (formulário, card, detalhe, progresso, evolução, lista), nova página de planejamento, ajuda e estilos.
- **Android:** nenhuma tela muda. O desvínculo recusado aparece como erro no formulário de hábito.
- **Desempenho:** a listagem de metas ganha somas em lote; o número de consultas não pode depender do número de metas.
