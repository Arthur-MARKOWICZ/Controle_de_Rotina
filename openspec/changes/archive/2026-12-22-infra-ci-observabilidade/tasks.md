# Tasks

## 1. Análise estática (#214)

- [x] 1.1 Adicionar `npm run lint` ao passo "Testar frontend" do `deploy.yml` e corrigir o que o oxlint apontar. Verificar: `npm run lint` sai 0.
- [x] 1.2 Configurar Spotless (imports não usados, espaço no fim, newline final) no `backend/pom.xml`; aplicar na base em commit separado. Verificar: `mvn spotless:check` verde e falhando com um import não usado.
- [x] 1.3 Configurar SpotBugs `threshold=High` (confirmar suporte a Java 25); corrigir ou excluir com justificativa. Verificar: `mvn compile spotbugs:check` verde.
- [ ] 1.4 Passo de análise do backend no `validate`. Verificar: execução no PR.
- [x] 1.5 Escolher versão do detekt compatível com Kotlin 2.5.0/JDK 25 (senão ktlint, anotando na change), gerar baseline e rodar no `mobile.yml`. Verificar: `./gradlew detekt` verde e falhando com violação nova.

## 2. Compressão e cache (#212)

- [ ] 2.1 Conferir com `curl -sI -H 'Accept-Encoding: gzip'` os cabeçalhos atuais em produção (o host pode mexer neles). Verificar: saída anotada no PR.
- [x] 2.2 `nginx.conf`: gzip, `location /assets/` imutável sem `always`, `no-cache` em `location /`. Verificar: `curl` contra o compose cobrindo os cenários de `entrega-frontend-http` (gzip, sem gzip, asset, 404, HTML, API).

## 3. E2E e proxy (#215)

- [x] 3.1 Criar `e2e/` (Playwright, `package.json` e lock próprios) com o cenário cadastrar → tarefa → gerar plano → aprovar → concluir, nos dois temas, falhando em `securitypolicyviolation`. Verificar: verde contra o compose local (inclui o cookie de refresh em `http://localhost`).
- [x] 3.2 Teste de prefixos a partir de `contract/openapi.json`, com os cabeçalhos do grupo 2 (7+ casos somados ao 3.1: asset imutável, 404, HTML `no-cache`, API `no-store`, gzip, prefixo sem HTML, 401 JSON). Verificar: remover um `location` do Nginx faz falhar citando o prefixo.
- [ ] 3.3 Job `e2e` no `deploy.yml` (só PR, rede `monitoring`, segredos descartáveis, logs como artefato na falha, `timeout-minutes: 10`) e entrada `npm /e2e` no `dependabot.yml`. Verificar: job verde em menos de 5 minutos.

## 4. CSP em bloqueio (#216)

- [ ] 4.1 **Usuário:** navegar o fluxo principal em produção, nos dois temas, e informar violações do console. Verificar: resposta anotada no PR.
- [x] 4.2 Trocar para `Content-Security-Policy` em todos os `location` do `nginx.conf` e atualizar o comentário. Verificar: E2E verde sem violações, fontes carregando, script externo injetado é bloqueado.

## 5. Alertas e painel (#217)

- [x] 5.1 Contador `rotina.job.falhas{job}` (zerado na subida) nos `catch` dos jobs; conferir a métrica de erro do `RefreshTokenLimpezaJob`. Verificar: ≥ 7 testes (sucesso; falha de um usuário sem parar os outros; falha na listagem; lock ocupado não conta; Google indisponível não conta; atraso com erro; contador em 0 na subida).
- [x] 5.2 `infra/observabilidade/`: regras (memória, job), painel Grafana, `README.md` com a instalação; `promtool check rules` e `test rules` no CI. Verificar: testes cobrem disparo e pico curto sem disparo.
- [ ] 5.3 No `vps-infra` (worktree própria, commit só com ordem do usuário): carregar `rules/*.yml` e o painel. Verificar: regras visíveis no Prometheus.
- [ ] 5.4 **Usuário:** derrubar o backend na VPS e confirmar o alerta. Verificar: notificação recebida.

## 6. Modelos (#233)

- [ ] 6.1 `.github/ISSUE_TEMPLATE/feature.yml` e `bug.yml` com critérios de aceite obrigatórios; `.github/pull_request_template.md`. Verificar: após o merge, "New issue" mostra os modelos.

## 7. Fechamento

- [x] 7.1 Rodar `mvn test`, `npm run test:coverage`, `npm run build`, testes do mobile e `openspec validate infra-ci-observabilidade --strict`. Verificar: todos verdes e limites de cobertura mantidos.
- [ ] 7.2 `infra/benchmark/benchmark.sh` (quando o PR #210 estiver na `main`). Verificar: sem regressão; baseline não é atualizado pelo agente.
  - Rodado em 22/12: reprovou com a máquina sobrecarregada (load 27); o usuário decidiu seguir sem o benchmark.
