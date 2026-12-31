# Design

## Context

Motivação em `proposal.md`; comportamento em `specs/`. O que condiciona a abordagem:

- `ObjetivoProgressoService` e `ObjetivoEvolucaoService` compartilham `RegrasContagemObjetivo`, inclusive a janela dos hábitos. O último ponto da evolução tem de ser igual ao progresso, e os marcos de horas dependem disso.
- `RegrasContagemObjetivo` ignora hábito `METRICA`, porque ele não tem duração. Os valores dele ficam em `habito_metrica_dia` (um registro por hábito e dia em BRT, só o dia atual é editável).
- A listagem já carrega vínculos e progresso em lote, e um teste (`ListagemConsultasIT`) trava o número de consultas.
- As entidades usam UUID atribuído pela aplicação. `save` do Spring Data com id preenchido faz `merge`.
- `V29`: toda tabela com `usuario_id` declara `ON DELETE CASCADE`, e FKs internas sem cascata são `DEFERRABLE INITIALLY IMMEDIATE`. `ExclusaoContaIT` confere.
- `HabitoService.criar` já valida e vincula. `substituirObjetivosHabito` **troca** o conjunto de metas do hábito.
- No web, `useAlteracoesNaoSalvas` já bloqueia a saída com dados preenchidos.

## Goals / Non-Goals

**Goals:**
- Uma só regra de período para avanço e evolução do alvo.
- Progresso em minutos, evolução em minutos e marcos inalterados para metas existentes.
- Escritas repetíveis sem duplicar, sem infraestrutura nova.

**Non-Goals:**
- Guardar avanço ou ritmo calculados.
- Misturar minutos e alvo num único percentual.
- Rascunho do planejamento salvo no servidor ou no navegador.

## Decisions

### 1. Modelo

```sql
ALTER TABLE objetivo
  ADD COLUMN inicio DATE,
  ADD COLUMN alvo_valor INTEGER,
  ADD COLUMN alvo_unidade VARCHAR(30),
  ADD COLUMN alvo_habito_id UUID;
-- ck: inicio <= prazo quando os dois existem
-- ck: alvo_valor nulo => unidade e hábito nulos; senão 1..10000000 e exatamente um dos dois
-- fk alvo_habito_id -> habito, DEFERRABLE INITIALLY IMMEDIATE

CREATE TABLE objetivo_lancamento (
  id UUID PRIMARY KEY, usuario_id UUID NOT NULL, objetivo_id UUID NOT NULL,
  data DATE NOT NULL, valor INTEGER NOT NULL CHECK (valor BETWEEN 1 AND 10000000),
  created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL);
-- fks com ON DELETE CASCADE; índice (objetivo_id, data DESC, created_at DESC) e (usuario_id)
```

A fonte é derivada: `alvo_habito_id` preenchido é `HABITO`. A unidade do hábito não é copiada, então renomeá-la no hábito vale na meta. Uma migration por issue (`inicio` na #315, alvo e lançamentos na #316, hábito na #317), com o próximo número livre na hora. Hoje a última é `V51`, e há um PR aberto que também traz migration.

*Alternativa descartada:* tabela `objetivo_alvo` 1:1. Só acrescenta join; a meta tem no máximo um alvo.

### 2. Formato na API

`ObjetivoResponse` ganha `inicio` e `alvo`:

```
alvo: { valor, unidade, fonte: MANUAL|HABITO, habitoId?, habitoTitulo?, habitoExcluido,
        avanco, percentual, ritmo?: { esperado, situacao: NO_RITMO|ATRASADA } } | null
```

`avanco` é inteiro de 64 bits, porque a soma pode passar de `int`. O request aceita `alvo: { valor, unidade?, habitoId? }`. `progresso` continua em minutos e continua sendo devolvido, mesmo com alvo: o MCP e os marcos dependem dele. A tela é que escolhe o que mostrar.

### 3. Período do alvo em `RegrasContagemObjetivo`

Nova função `periodoAlvo(objetivo, vinculoCreatedAt, hoje)`:
- início: `inicio`; sem ele, dia do vínculo na fonte hábito e sem limite na fonte manual;
- fim: mais cedo entre hoje, prazo e dia do encerramento.

Ela é diferente da janela em minutos, que começa no mais tarde entre vínculo e `inicio`. Decisão do usuário: o alvo conta desde o início da meta; os minutos seguem como hoje. Um teste cobre os dois lados com a mesma meta.

Meta não iniciada: `progresso` nulo e evolução vazia são decididos no começo dos dois services, antes de qualquer soma.

### 4. Cálculo em lote

`ObjetivoAlvoService.calcularLote(objetivos)` faz no máximo quatro consultas por página: lançamentos das metas manuais, valores diários dos hábitos fonte no intervalo mínimo e máximo, títulos e unidades desses hábitos (incluindo excluídos) e as datas de vínculo. O recorte por meta é feito em memória com `periodoAlvo`, e a evolução usa as mesmas linhas. Assim o último acumulado é igual ao avanço por construção.

*Alternativa descartada:* `SUM` no banco. Repetiria em SQL a regra de fuso e encerramento.

O hábito fonte é buscado por id, e não por `ObjetivoConjunto`, que descarta excluídos.

### 5. Vínculo da fonte

- Definir a fonte chama um novo `vincularHabito` **aditivo**, que não mexe nos outros vínculos e exige meta ativa só quando cria vínculo.
- `substituirObjetivosHabito` recusa remover uma meta em que o hábito é a fonte (409). Sem isso, a data de vínculo sumiria e uma meta sem `inicio` mudaria de valor.

*Alternativa descartada:* desvincular remove o alvo. Apagaria uma escolha da pessoa por efeito colateral.

### 6. Idempotência pelo id do cliente

`POST /objetivos/{id}/lancamentos` e `POST /objetivos/lote` recebem ids gerados pelo cliente. Repetição devolve o que existe com 200, sem alterar.

- Lançamentos: a linha da meta é travada (`FOR UPDATE`) em criar, corrigir e remover. Isso serializa requisições iguais e a corrida com o encerramento.
- Lote: trava a linha do usuário, como `HabitoMetricaService`.
- A existência do id é verificada sem filtrar por usuário e a gravação usa `persist`, nunca `save`. Com `merge`, um id de outra conta **sobrescreveria** a linha dela.
- Corrida residual entre metas diferentes cai na chave primária e vira 409.

*Alternativas descartadas:* cabeçalho `Idempotency-Key`, que exige tabela e expiração; `PUT` que cria ou substitui, em que uma repetição atrasada desfaria uma correção.

Limite aceito: repetir a criação depois de remover o lançamento cria de novo.

### 7. Filtros por período

`ObjetivoSpecs.tocaAno(ano)` traduz a spec em predicados, comparando `created_at` e `encerrado_em` com o instante da virada do ano em BRT:

```
início ok: inicio <= 31/12  OU (inicio nulo E (created_at < 1º/01 seguinte OU prazo <= 31/12))
fim ok:    prazo  >= 01/01  OU (prazo nulo  E (encerrado_em nulo OU encerrado_em >= 01/01))
e não (inicio nulo E prazo nulo)
```

O índice `(usuario_id, status)` já reduz bem o conjunto; nenhum índice novo.

### 8. Lote

`ObjetivoPlanejamentoService.criar` roda numa transação e reusa `ObjetivoService.criar` e `HabitoService.criar`. Ao capturar `ErrorResponseException` de um item, acrescenta `indice` e relança. Request por meta: `id`, `titulo`, `inicio`, `prazo`, `alvo: { valor, unidade? , somarDoHabito }`, `habitoId` ou `habitoNovo` (`CriarHabitoRequest`, com `objetivoIds` ignorado).

`/objetivos/lote` não conflita com `/{id}`, que não tem `POST`. A rota fica fora da allowlist do agente.

### 9. Telas

- `ObjetivoProgresso` fica para minutos. Um `ObjetivoAvanco` novo cuida do alvo, e os dois usam a mesma barra visual.
- `montarSerie` passa a receber pontos genéricos e um formatador ("1h 15min" ou "3 livros"), sem duplicar o gráfico.
- O id do lançamento é gerado ao abrir o formulário e só troca depois do sucesso. Assim "Tentar de novo" reusa o mesmo.
- `/metas/planejar` é página, não drawer: três passos com listas não cabem bem no painel, sobretudo no celular. O estado é um `useReducer` com uma entrada por meta e **id estável**, que é o mesmo enviado no lote. Remover ou renomear uma linha não desloca período nem hábito.
- A linha do ano é uma grade de 12 botões (6 colunas, 4 no celular) com `aria-pressed` e foco móvel por setas. O primeiro acionamento define o início, o segundo o fim, e um terceiro recomeça.
- O erro com `indice` ou `metas[n]` abre o passo do campo que falhou.

## Risks / Trade-offs

- [Meta antiga com hábito de métrica vinculado] → nada muda até a pessoa definir um alvo.
- [Percentual do alvo e minutos divergem] → esperado; a tela mostra só um dos dois.
- [Hábito com unidade diferente do alvo, como páginas e livros] → a unidade exibida é sempre a do hábito, e o planejamento só pré-marca a soma quando as unidades são iguais.
- [Android recusa salvar um hábito ao tirar a meta em que ele é a fonte] → a mensagem da API já aparece no formulário.
- [Mais consultas na listagem] → número constante, conferido no `ListagemConsultasIT` e no benchmark.
- [Change grande] → tarefas em cinco blocos, um por issue, cada um entregável em PR próprio e na ordem.

## Migration Plan

Migrations só acrescentam colunas nulas e uma tabela, sem preencher dados. Ordem de deploy: backend, depois web. Reverter o backend deixa colunas sem uso. Um alvo criado nesse intervalo permanece no banco.
