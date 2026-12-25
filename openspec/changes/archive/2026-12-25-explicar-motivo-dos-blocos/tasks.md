# Tasks

## 1. Motor e persistência

- [x] 1.1 Criar `MotivoBloco` e preenchê-lo em `BlocoAlocado` (reserva, fila geral, hábito), preservando-o na marcação de `truncado`; verificar com testes do motor com `Clock`/datas fixas: reserva, fila geral, atrasada, sem prazo, saldo decrescente em dois blocos, hábito, capacidade 0 sem bloco
- [x] 1.2 Preencher `minutosFora` e `prazo` em `ItemNaoAlocado` nos caminhos da geração; verificar com testes: prazo estourado, sem prazo, capacidade 0, hábito (nulos) e JSONB antigo desserializando com nulos
- [x] 1.3 Migration `V49` com `bloco_plano.motivo`, mapeamento na entidade e gravação na geração; verificar com IT que gera um plano, edita a tarefa e lê o motivo original
- [x] 1.4 Gravar `MANUAL` e `AVULSO` e copiar o motivo na divisão e na proposta (`PlanoAjusteService`, `PropostaService`, slots avulsos de tarefa e hábito); verificar com um IT por caminho e um de bloco antigo com motivo nulo

## 2. API, export e contrato

- [x] 2.1 Expor `motivo` (`@Nullable`) em `BlocoPlanoResponse`, os dois campos em `ItemNaoAlocadoResponse` e o motivo no export; verificar com IT da resposta, do 404 de outro usuário e do export
- [x] 2.2 Regenerar o contrato (`mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, `npm run gerar:contrato`, `pnpm gerar:contrato`); verificar que `ContratoOpenApiIT`, a validação dos modelos Kotlin e o typecheck do front e do MCP passam

## 3. Front

- [x] 3.1 Formatar o motivo em `home/justificativa.ts` (relativo à data do plano), removendo `formatarJustificativaBloco`; verificar com testes: cada origem, prazo no mesmo dia, antes e depois, virada de ano, atrasada, motivo nulo
- [x] 3.2 Mostrar o motivo em `BlocoCard` no rascunho e no aprovado (`HomePage`, `BlocoExecucaoItem`), substituindo `mostrarJustificativa` e `motivoRecorrencia`; verificar com testes de componente nos dois estados e bloco sem motivo
- [x] 3.3 No `ConflitoBanner`, mostrar minutos fora/prazo e o link de cada item; verificar com testes: tarefa com prazo, item sem dados, hábito, plano aprovado sem "Adicionar"
- [x] 3.4 Atualizar o texto de ajuda do plano em `ajuda/conteudoAjuda.ts`; verificar `conteudoAjuda.test.ts`

## 4. Verificação

- [x] 4.1 Rodar `mvn test`, `npm run test:coverage` e `npm run build`; verificar que passam e que os pisos de cobertura se mantêm ou sobem
- [x] 4.2 Gerar um plano no navegador com reserva, hábito, tarefa atrasada e item que não cabe; verificar o texto de cada bloco no rascunho e após aprovar, em desktop e 375px
