# Tasks

## 1. Medição

- [x] 1.1 Criar `ListagemConsultasIT` (estatísticas do Hibernate ligadas só nele) com o teste de 2 × 10 itens para `/tarefas`, `/habitos`, `/habitos/do-dia` e `/habitos/panorama`, com vínculos por item; verificar que os de hábito falham por contagem crescente antes da correção.
- [x] 1.2 Acrescentar `/projetos`, `/objetivos`, `/decidir`, `/execucoes`, `/planos` e `/calendario`; verificar rodando o IT e anotando quais falham.

## 2. Correção

- [x] 2.1 Adicionar `spring.jpa.properties.hibernate.default_batch_fetch_size=100` em `application.properties`; verificar que os testes de hábito passam.
- [x] 2.2 Para cada listagem que ainda crescer, trocar a consulta por item por consulta em lote no service; verificar que `ListagemConsultasIT` passa inteiro.
- [x] 2.3 Acrescentar os casos de outro usuário, soft-deleted, lista vazia, dias/lembretes corretos por hábito e 401; verificar que passam.

## 3. Integração

- [x] 3.1 Rodar `cd backend && mvn test` e confirmar suíte verde e cobertura acima do limite.
- [ ] 3.2 Rodar `infra/benchmark/benchmark.sh` e confirmar saída 0; em violação, parar e mostrar o relatório (nunca usar `--atualizar-baseline`).
