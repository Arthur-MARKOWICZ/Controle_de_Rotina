# Design

## Context

- Não há relações JPA entre entidades; os services já carregam tags, objetivos, projetos e esperas em lote (`mapear*`, `findAllById`).
- As únicas associações são as duas `@ElementCollection(fetch = EAGER)` de `Habito`, carregadas com um select por hábito.
- `src/test/resources/application.yml` sobrepõe o `application.yml` principal nos testes; `application.properties` vale nos dois.
- `open-in-view` é `false`.

## Goals / Non-Goals

**Goals:** contagem de consultas constante, protegida por teste.

**Non-Goals:** reduzir o número absoluto de consultas; batch de escrita; consultas por dia no histórico semanal (fixas em 7); cenários novos no benchmark.

## Decisions

1. **`spring.jpa.properties.hibernate.default_batch_fetch_size=100` em `application.properties`.** Uma linha cobre as duas coleções e qualquer associação futura.
   - `@BatchSize` nas coleções: resolve só `Habito` e precisa ser lembrado a cada associação nova.
   - `@EntityGraph`/`join fetch`: duas coleções no mesmo join geram produto cartesiano e quebram a paginação.
   - Trocar EAGER por LAZY: arriscado com `open-in-view=false` e não melhora a contagem.
   - 100 é o `max-page-size`, então uma página sempre cabe em um lote.
2. **Contar com as estatísticas do Hibernate** (`hibernate.generate_statistics=true` só nas propriedades do IT, `getPrepareStatementCount()`), sem dependência nova. O código principal não usa `JdbcTemplate` nem SQL fora do Hibernate.
3. **Comparar 2 itens com 10 itens** em vez de fixar um número máximo por endpoint: é o critério da issue e não quebra quando uma consulta fixa é adicionada.
4. **Um único IT** (`ListagemConsultasIT`), com vínculos distintos por item para o cache de primeiro nível não esconder consultas. Uma requisição de aquecimento antes de cada medida neutraliza o cache do filtro JWT e escritas preguiçosas na leitura.

## Risks / Trade-offs

- [`/habitos/do-dia` e `/habitos/panorama` não paginam: acima de 100 hábitos há mais um lote a cada 100] → aceito; volume irreal para uso pessoal.
- [A propriedade é global e vale para todo carregamento por id] → a suíte completa do backend roda antes do PR.
- [Ambiente de benchmark varia] → rodar o benchmark na máquina do usuário; em regressão, parar e mostrar o relatório, sem atualizar o baseline.
