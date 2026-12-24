# Tasks

Toda unidade com lógica segue a regra 1 + 3 + 3 (AGENTS.md).

## 1. Janelas e capacidade (backend)

- [x] 1.1 Migration `V45` (tabela `janela_horario`; `bloco_plano.hora_inicio` e `fora_janela`) e entidade/repositório; verificar com `mvn test` subindo o schema
- [x] 1.2 `GET`/`PUT /capacidades/janelas` com validações, trava por usuário e nova proposta para dia aprovado; IT cobrindo os cenários de cadastro, isolamento e concorrência
- [x] 1.3 Export e exclusão de conta incluem as janelas; estender os testes de export/exclusão
- [x] 1.4 `CapacidadeResolvidaService` aplica o limite das janelas e devolve `minutosForaDasJanelas`; testes com os cenários de capacidade e de Google, e calendário usando o mesmo valor

## 2. Posicionamento e divisão (backend)

- [x] 2.1 `PosicionadorJanelas` (função pura); testes unitários: empilhamento, janela seguinte, não cabe, trechos ocupados, sem janela, limites
- [x] 2.2 Aplicar na geração e no ajuste (adicionar/remover); `horaInicio`, `foraDaJanela`, `podeDividir` no bloco e `horaInicio` no calendário; ITs de estabilidade e de usuário sem janelas
- [x] 2.3 `POST /planos/{planoId}/blocos/{blocoId}/dividir`; IT com 200, 409, 404, chamada repetida e estado inalterado; conferir que executar/concluir as partes continua correto
- [x] 2.4 Feed iCal usa o horário do bloco e omite os fora da janela; testes do gerador e do serviço
- [x] 2.5 Regenerar contrato (`ContratoOpenApiIT`, `gerar:contrato` no front e no MCP) e verificar que não há diff pendente

## 3. Web

- [x] 3.1 Editor de janelas na `CapacidadePage` e cliente de API (matriz 2xx/400/401/404/409/500/HTML); `npm run test:coverage`
- [x] 3.2 Horário, aviso e "Dividir" no plano do dia; horário no calendário; testes dos componentes e hooks
- [x] 3.3 Aviso de `minutosForaDasJanelas` e revisão de todo cálculo que usa `horas`/`minutosOcupados` (grep no front e no MCP) para descontar o campo novo; verificar com testes e `npm run build`

## 4. Android

- [x] 4.1 Campos novos no modelo do `shared` e conferir que o JSON ignora desconhecidos e que os cálculos de capacidade descontam o campo novo; testes de desserialização
- [x] 4.2 Horário e aviso na tela Hoje; `./gradlew :shared:jvmTest :shared:koverVerifyJvm`

## 5. Integração

- [x] 5.1 Subir o app, configurar janelas, gerar plano, dividir um bloco, aprovar e abrir o feed iCal; conferir também um usuário sem janelas
- [x] 5.2 Elevar os limites de cobertura para o novo piso e rodar `infra/benchmark/benchmark.sh` antes do PR (sem atualizar baseline). Benchmark reprovado em 2026-12-23; o usuário mandou seguir sem passar
