# Tasks

## 1. Banco e domínio

- [x] 1.1 Criar `V36__habito_lembrete.sql` (PK composta, `CHECK IN (0,5,10)`, FK `ON DELETE CASCADE`) e verificar que `mvn test` sobe o schema sem erro e que um insert com valor 3 é rejeitado.
- [x] 1.2 Mapear `lembretesMinutosAntes` em `Habito` como `@ElementCollection` EAGER (`Set<Integer>`), com construtores e `atualizar` aceitando o conjunto; verificar com teste de repositório que persiste e recarrega.
- [x] 1.3 Criar `AntecedenciaLembreteInvalidaException` e `LembreteSemHorarioException` em `shared/exception` e verificar `status` 400 e `title` exatos em teste unitário.

## 2. API de hábito

- [x] 2.1 Adicionar `lembretesMinutosAntes` em `CriarHabitoRequest`, `HabitoResponse`, `HabitoDoDiaResponse` e `HabitoExport`, sempre como lista não nula ordenada; verificar nos testes de contrato dos DTOs.
- [x] 2.2 Adicionar `lembretesMinutosAntes` + `lembretesMinutosAntesPresente` em `AtualizarHabitoRequest` (desserializador) e verificar que omitido, `[]` e lista preenchida chegam distinguíveis.
- [x] 2.3 Implementar as regras em `HabitoService` (validar valores, exigir horário no estado resultante, limpar ao remover horário, dedup, vale para TEMPO e METRICA) e verificar com os testes 1+3+3 abaixo.
- [x] 2.4 Testes `HabitoService`/IT (≥ 7 cenários): criar com horário e {5,10} → 201 e GET/do-dia devolvem; PATCH sem campo mantém; PATCH `[]` remove; `{5,5}` vira um; limpar horário sem enviar lista apaga; outro usuário → 404 sem alterar; sem horário → 400 `$.title` "Lembrete exige horário preferencial"; valor 15 → 400 `$.title` "Antecedência de lembrete inválida"; PATCH `[5]` em hábito sem horário → 400 sem alterar; hábito anterior à funcionalidade → lista vazia; hábito METRICA com lembretes → 201.
- [x] 2.5 Incluir lembretes no `ExportResponse` e cobrir com teste (export traz os valores; exclusão da conta remove a tabela) e verificar que o teste LGPD existente continua verde.

## 3. Contrato

- [x] 3.1 Rodar `mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, `npm run gerar:contrato` no front e `pnpm gerar:contrato` no `mcp`; verificar com `git diff` que só o campo novo mudou e que o CI de contrato não acusa defasagem.
- [x] 3.2 Rodar `cd mobile && ./gradlew :shared:jvmTest` com o contrato novo e verificar o `ContratoModelosTest` (o vermelho antes da 3.3 não foi observado; o verde final com o modelo novo está evidenciado na 3.3).

## 3b. Mobile (só leitura)

- [x] 3.3 Adicionar `lembretesMinutosAntes: List<Int> = emptyList()` em `HabitoDoDia` (`mobile/shared/.../api/Modelos.kt`) e verificar que `ContratoModelosTest` volta a ficar verde.
- [x] 3.4 Testes de desserialização (≥ 7 cenários, em `ApiHttpTest` ou novo teste de modelo): resposta com [0,10] lê os dois; campo ausente (servidor antigo) vira lista vazia; lista vazia; ordem preservada; valor desconhecido (15) não derruba o parse; JSON malformado dá o erro esperado do cliente; hábito METRICA com lembretes. Verificar com `./gradlew :shared:jvmTest :shared:koverVerifyJvm` e, se o piso subir, elevar o limite do `kover {}`.

## 4. Web

- [x] 4.1 Em `habitoForm.ts`: estado `lembretesMinutosAntes`, envio na criação/edição (lista vazia sem horário) e função pura `horaDoLembrete`; verificar com testes unitários (07:00 → 07:00/06:55/06:50, 00:05 → 23:55 dia anterior, 00:00, 23:59).
- [x] 4.2 Em `HabitoCampos.tsx` e `habitos.css`: bloco "Avisar no celular" (switch derivado, três checkboxes com hora, desabilitado sem horário, novo hint, aviso ao limpar horário); verificar no navegador embutido contra `.ui-opcoes/habito-lembretes.html` em largura desktop e mobile. Conferido em 2026-12-06 com backend e Postgres descartáveis: bloco desabilitado sem horário; horas 07:00/06:55/06:50; 00:05 mostra 23:55 (dia anterior); switch liga "Na hora"; limpar horário zera e avisa; layout sem overflow a 375px.
- [x] 4.3 Testes `HabitoCampos` (≥ 7 cenários): ligar marca "Na hora"; desligar desmarca; desmarcar a última desliga o switch; sem horário bloco desabilitado; definir horário habilita sem marcar; limpar horário com lembretes mostra aviso e zera; limpar sem lembretes não avisa; erro 400 do servidor mostra a mensagem e mantém os valores. Verificar com `npm run test:coverage`.
- [x] 4.4 Verificar `npm run build` (`tsc -b` inclui os testes; usar `vi.mocked(...)`) e atualizar `API_PROXY.md` apenas se algo mudar (esperado: nada).

## 5. Fechamento

- [x] 5.1 Elevar os limites de cobertura das stacks tocadas ao novo piso medido, se subir (regra "limite só sobe") e verificar o gate no CI local. Medido: front 90,89% linhas / 86,05% branches (limites 90/86 já no piso, sem elevar); jacoco e kover passaram no gate sem exigir mudança.
- [x] 5.2 Registrar na issue #122 que o critério "bloco oculto" virou "bloco desabilitado" e verificar o texto no PR.
