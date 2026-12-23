# Tasks

Cada unidade com lógica segue o mínimo "1 + 3 + 3" do `AGENTS.md`.

## 1. Persistência e consentimento

- [x] 1.1 Criar a migration V43 (colunas na conexão, tabela `google_calendar_ocupacao`), entidade e repositório; verificar com os ITs subindo o schema
- [x] 1.2 `ocupacao=true` em `/instalar`, `scope` na troca do código, ampliação de permissão em `confirmar`; verificar com testes dos cenários do delta `integracao-google-calendar`
- [x] 1.3 `PUT`/`DELETE /integracoes/google/ocupacao` e os campos novos do status; verificar com ITs (400/404/409, outro usuário, DELETE repetido)

## 2. Leitura da ocupação

- [x] 2.1 Função pura de minutos por dia (união, recorte na janela, meia-noite); verificar com unitários de `Clock` fixo, incluindo virada de mês/ano
- [x] 2.2 `events.list` da agenda principal no `GoogleCalendarClient` com filtros e paginação; verificar com o Google falso (dia inteiro, livre, recusado, malformado, 401/429/500)
- [x] 2.3 Gravar a ocupação na rodada de sync e apagar ao desativar/revogar; verificar falha que mantém o valor anterior e desconexão que não deixa linhas
- [x] 2.4 Incluir janela e ocupação no export LGPD; verificar no IT de export e no de exclusão de conta

## 3. Desconto na capacidade

- [x] 3.1 `minutosOcupados` no resolver e uso do disponível em geração, ajuste e calendário; verificar com testes por consumidor e um IT de geração com Google fora do ar
- [x] 3.2 Regenerar o contrato (`ContratoOpenApiIT` com `-Dcontrato.atualizar=true`, `gerar:contrato` no front e no MCP); verificar `ContratoModelosTest` do mobile e os testes do MCP
- [x] 3.3 Rodar `cd backend && mvn test` e elevar o limite do JaCoCo se o piso subir

## 4. Web

- [x] 4.1 API e card "Descontar compromissos" em `GoogleIntegracaoCard`; verificar com os testes do card e da API (matriz de erros do `AGENTS.md`)
- [x] 4.2 Aviso do desconto no plano do dia e no calendário; verificar com testes (com desconto, dia zerado, sem desconto)
- [x] 4.3 `npm run build` e `npm run test:coverage`; elevar o limite se o piso subir

## 5. Integração

- [x] 5.1 Documentar o escopo novo onde as variáveis `APP_GOOGLE_*` são descritas; conferir que o passo do console está lá
- [x] 5.2 Rodar `infra/benchmark/benchmark.sh` e reportar o resultado (sem atualizar o baseline) — rodado em 23/12: falhou em p95 e req/s com a máquina carregada
- [ ] 5.3 Teste manual com conta Google real: autorizar, criar reuniões sobrepostas e um dia inteiro, conferir o desconto na tela
