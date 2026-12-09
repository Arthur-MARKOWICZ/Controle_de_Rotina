# Tasks

## 1. Backend: panorama dos hábitos

- [x] 1.1 Criar `HabitoPanoramaService` (aderência 14d e 14d anteriores, dias sem cumprimento, classificação, `Clock` injetado) e verificar com testes unitários dos limites: 7 dias, 50%, queda de 15 pontos, hábito novo, meia-noite BRT, hábito por quantidade
- [x] 1.2 Criar `HabitoPanoramaResponse` e `ClassificacaoHabito` (aderência `@Nullable`) e `GET /habitos/panorama` no `HabitoController`; verificar com IT: 200 com ordenação por risco, lista vazia, 401, hábito de outro usuário/pausado/excluído ausentes (status e `$.title` nos erros)
- [x] 1.3 Regenerar o contrato (`mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, `npm run gerar:contrato` no web e `pnpm gerar:contrato` no mcp) e verificar que `ContratoOpenApiIT` e o CI de contrato passam sem diff
- [x] 1.4 Rodar `mvn test` e verificar que a cobertura (JaCoCo) não cai; subir o limite se o novo piso permitir
  - Verificado: JaCoCo 94,38% linhas / 80,82% branches arredonda para os mesmos 0,94/0,80; piso não subiu, `pom.xml` mantido.

## 2. Frontend: página do hábito

- [x] 2.1 Criar `HabitoPaginaPage` em `/habitos/:id` (rota irmã, `nova` segue drawer) com modo leitura, badge e cartões-resumo; verificar com teste de componente: leitura, 404, excluído com Restaurar
- [x] 2.2 Implementar edição por seção com `PATCH` parcial, Salvar/Cancelar, uma seção por vez e confirmação ao trocar; verificar com testes: salvar, cancelar sem requisição, troca com pendência, 400, rede/timeout, 409
- [x] 2.3 Mover Pausar/Reativar para o cabeçalho, Estado/sequência, histórico de 84 dias e Zona de risco com confirmação; verificar com testes: pausar com seção em edição, 409, sessão ativa, excluir e cancelar, histórico com erro
- [x] 2.4 Aviso de saída ao voltar com seção alterada; verificar com teste de "Descartar?"
- [x] 2.5 Remover o modo editar do `HabitoDrawer` e a rota filha `:id`, ajustar `HabitosPage`/`App.tsx` e `styles/habitos.css`; verificar `npm run build` (tsc dos testes) e a suíte do front sem referências ao drawer de edição

## 3. Frontend: página de histórico

- [x] 3.1 Criar cliente `buscarPanoramaHabitos` com a matriz padrão (2xx, 400, 401→refresh, 404, 409, 500/timeout, HTML do proxy/JSON inválido) e verificar com testes
- [x] 3.2 Criar `HabitosHistoricoPage` em `/habitos/historico` (totais, linhas por risco, "Ver", vazio, erro com "Tentar de novo", acessibilidade) e link na lista de hábitos; verificar com testes de cada estado e navegação por teclado
- [x] 3.3 Atualizar `API_PROXY.md` só para registrar que `/habitos/panorama` usa o prefixo existente, e verificar `npm run dev` abrindo `/habitos/historico` sem `Unexpected token '<'`

## 4. Fechamento

- [x] 4.1 Escrever os deltas MODIFIED/REMOVED em `ui-habito-drawer-estado`, `ui-habito-descarte-alteracoes` e `ui-habito-historico` trocando drawer por página; verificar com `openspec validate habito-pagina-edicao-e-panorama --strict`
- [x] 4.2 Rodar `npm run test:coverage` e subir o limite em `vite.config.ts` ao novo piso; verificar o gate verde
  - Verificado: front 91,36% linhas / 86,48% branches arredonda para os mesmos 91/86; piso não subiu, `vite.config.ts` mantido.
- [x] 4.3 Conferir no navegador (`preview_start`) os fluxos: editar uma seção, pausar, ver histórico com os três grupos, em desktop e mobile
