# Tasks

## 1. Backend: título único

- [x] 1.1 Reproduzir a edição: IT que faz PUT/PATCH de `titulo` livre em hábito de tempo e de quantidade e verifica o novo título e dados intactos (se falhar, corrigir a causa raiz)
- [x] 1.2 Criar `HabitoTituloDuplicadoException` (409, `title` "Hábito já existe", propriedade `titulo`) e os dois `existsBy…IgnoreCase…DeletedAtIsNull` em `HabitoRepository`
- [x] 1.3 Aplicar a checagem em `HabitoService.criar` e `atualizar` (só com `titulo` presente, excluindo o próprio id) e verificar com `mvn test -Dtest=HabitoServiceTest`
- [x] 1.4 Testes "1+3+3": `HabitoServiceTest` e `HabitoIT` cobrindo feliz (renomear livre), anomalias (próprio título/caixa diferente, pausado conta, excluído não conta, outro usuário não conta, update sem título) e erros (409 + `$.title` + `$.titulo` na edição e na criação, estado inalterado)
- [x] 1.5 Rodar `ContratoOpenApiIT`; regenerar `contract/openapi.json` e tipos só se o contrato mudar

## 2. Frontend: mostrar o erro

- [x] 2.1 Teste em `HabitoPaginaPage.test.tsx`: 409 ao salvar "Como medir" mostra a mensagem, mantém a seção aberta com o texto digitado e o `<h1>` com o título antigo; ajustar o mapeamento da mensagem se falhar
- [x] 2.2 Teste equivalente em `HabitoDrawer.erros.test.tsx` para criação com título duplicado
- [x] 2.3 Rodar `npm run test:coverage` e `npm run build` em `frontend/frontend-web` sem erros

## Workflow follow-up

- Arquivar o change após revisão.
