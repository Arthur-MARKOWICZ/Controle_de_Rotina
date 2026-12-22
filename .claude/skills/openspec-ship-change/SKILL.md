---
name: openspec-ship-change
description: Executa uma change do OpenSpec de ponta a ponta com subagentes - escreve os testes primeiro (TDD, sem rodar), implementa, roda a suíte uma vez, verifica e faz code-review em paralelo (para se houver achado alto ou pior), sobe a aplicação e testa como usuário real (web no Chrome; desktop e mobile quando existirem), repete os testes antes do commit só se o código mudou, e então faz sync, archive, commit e PR com CI. Qualquer WARNING, CRITICAL, achado alto ou teste que falhe para e devolve ao usuário. Use quando o usuário disser "openspec ship", "ship change", "implementa e abre o PR" ou pedir para tocar uma change inteira.
---

Leva uma change do OpenSpec da implementação até o PR, parando em qualquer sinal de problema.

**Entrada:** nome da change (ex.: `busca-por-palavra-chave`). Se omitido, rode `openspec list --json`; se houver só uma ativa use-a, senão pergunte qual.

## Alvos de teste deste repo

- **Web** (sempre): backend `mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=local` (porta 8080) + `npm --prefix frontend/frontend-web run dev` (5173). Veja `.claude/launch.json`, `docker-compose.yml` e `AGENTS.md`.
- **Mobile Android** (se a change tocar `mobile/` ou o contrato da API): AVD `rotina_test` (API 37). Suba com `~/Android/Sdk/emulator/emulator -avd rotina_test -no-window -no-audio -no-snapshot -gpu swiftshader_indirect -memory 2048`, espere `sys.boot_completed`, rode `cd mobile && ./gradlew :androidApp:installDebug`. O app fala com o backend em `http://10.0.2.2:8080`. Rode também `./gradlew :shared:jvmTest`.
- **Desktop**: não existe neste repo.

Só teste um alvo se a change o afeta; o que não puder ser testado (ferramenta ausente, emulador sem RAM) vai para "não coberto" no relatório e no PR. Nunca declare "testado" sem ter visto o resultado.

## Velocidade (vale para todos os passos)

- **Leia uma vez, repasse o caminho**: leia proposal/design/specs/tasks só uma vez; dê aos subagentes os caminhos desses artefatos e a lista de arquivos alterados (`git diff --name-only`) em vez de pedir que re-explorem o repo.
- **Suíte completa só no fim da implementação** (passo 3) e de novo só se algum código mudar depois. Nada de rodar a suíte por task nem repetir o verify "por garantia".
- **Subagentes independentes vão na mesma mensagem** (em paralelo).

## Passos

1. **Pré-checagem**
   - `openspec list --json` com `root` não nulo; `openspec status --change "<nome>" --json`.
   - `git status`: se estiver em `main`, crie/troque para uma branch `feat/<nome>`. Se houver alterações não relacionadas, avise o usuário antes de seguir.

2. **Testes primeiro (subagente, TDD só na escrita)**
   - Dispare UM subagente `general-purpose` que invoca a skill `tdd-dev:tdd-dev` **apenas para escrever** os testes automatizados a partir dos cenários das specs da change (um por requisito/cenário relevante, nos padrões de teste do projeto).
   - **Não rode os testes agora**: não existe etapa "vermelho". Do TDD vale só "testes antes do código". Não commitar.
   - Esses testes são o alvo do passo 3; só devem ser alterados se contradisserem a spec.

3. **Implementar (subagente)**
   - Dispare UM subagente `general-purpose` (nunca implemente no contexto principal). Prompt: invocar a skill `openspec-apply-change` para a change `<nome>`, fazer todas as tasks, marcar `[x]` em `tasks.md`, **sem rodar a suíte a cada task** (no máximo um teste isolado para destravar algo).
   - **Ao terminar toda a implementação, rodar a suíte completa do projeto UMA vez** (todos os testes, os mesmos que o CI roda: backend `mvn -B test`; frontend web `npm run test:coverage` e `npm run build`; mcp `pnpm typecheck` e `pnpm test:coverage`; mobile `./gradlew test` só se a change tocar `mobile/` ou `contract/`; confira `.github/workflows/`). Falhou → corrigir e rodar de novo.
   - **Não commitar, não dar push, ficar na branch atual**; reportar o que fez, o resultado da suíte e o que não verificou.
   - Se o subagente reportar bloqueio, dúvida de design ou task não concluída → **PARE** e passe ao usuário.

4. **Verify + Code-review em paralelo (subagentes independentes, na MESMA mensagem)**
   - **Verify**: invoca `openspec-verify-change` para `<nome>`. **Não reexecuta a suíte completa** (já rodou no passo 3, nesta mesma árvore); só roda um teste pontual se desconfiar de algo. Relatório CRITICAL / WARNING / SUGGESTION.
   - **Code-review**: invoca a skill `code-review` (nível `high`) sobre o diff da branch contra `main`. Só reporta, não edita. Classifique cada achado como crítico / alto / médio / baixo.
   - **Security-review** (também em paralelo): só se o diff tocar tokens, autenticação, criptografia, SQL ou entrada externa; invoca a skill `security-review`.
   - Enquanto eles rodam, faça o passo 5 no contexto principal.
   - Depois que **todos** voltarem, decida:
     - **CRITICAL ou WARNING no verify** → PARE: mostre os achados (resumidos, com arquivo/linha) e pergunte o que fazer (corrigir via subagente, ignorar, ajustar spec).
     - **Achado alto ou crítico no review/security** → PARE. Mostre-os ao usuário (arquivo, linha, cenário de falha) e espere; **só continue se o usuário mandar**. Não corrija sozinho.
     - Só médio/baixo/SUGGESTION → liste no relatório e no PR e siga.

5. **Teste como usuário real** (em paralelo com o passo 4)
   - Suba a aplicação de verdade (stack local do repo, ver "Alvos de teste") e use-a como um usuário: percorra os cenários da spec da change (caminho feliz + ao menos um erro esperado + um caso de borda), com conta/dados de teste locais.
   - **Web:** use o Chrome do plugin (`mcp__claude-in-chrome__*`; carregue as tools com UM `ToolSearch`). Navegue, clique, preencha, e confira `read_console_messages` e `read_network_requests` (sem erros 4xx/5xx inesperados nem HTML no lugar de JSON). Se o Chrome não estiver disponível, use o navegador embutido (`mcp__Claude_Browser__*`) e avise.
   - **Desktop / Mobile:** conforme "Alvos de teste". Em Android use `adb install`, `adb shell input` e `uiautomator dump` (árvore de UI em texto) + `screencap`.
   - Registre, por cenário, o que foi feito e o resultado observado (guarde o roteiro: ele pode ser repetido no passo 7).
   - Qualquer falha, erro de console ou comportamento diferente da spec → PARE e mostre ao usuário. Não "conserte até passar".
   - Ao terminar, derrube os servidores/emuladores que você subiu e não deixe dados de teste fora do ambiente local.

6. **Sync e archive**
   - Só chegue aqui com verify limpo, nenhum achado alto/crítico e testes de usuário ok. Invoque `openspec-sync-specs` e depois `openspec-archive-change` para `<nome>` (sem confirmação extra: os passos anteriores limpos são a autorização).

7. **Reteste mínimo e benchmark antes do commit**
   - O archive só move arquivos de `openspec/`: rode apenas `openspec validate`.
   - **Só se algum código mudou depois do passo 3** (correções vindas do verify/review/teste de usuário): rode de novo a suíte completa e o **mesmo roteiro** do passo 5, e compare com o resultado anterior. Qualquer diferença (teste novo falhando, cenário que antes passava) → PARE e mostre ao usuário.
   - Sem mudança de código, não repita suíte nem roteiro.
   - **Benchmark de desempenho** (local, nunca no CI): rode `infra/benchmark/benchmark.sh` (~3 min, ~6 com confirmação; Docker). Código de saída ≠ 0 (regressão de p95/req/s/RAM, 5xx, cenário sem baseline, baseline ausente ou stack que não sobe) → PARE antes do commit/push/PR, mostre as violações do relatório em `reports/benchmark-*.md` e espere a decisão do usuário: corrigir a regressão ou aceitar o novo valor. **Nunca** use `--atualizar-baseline` por conta própria; só o usuário manda aceitar, e então o `openspec/benchmark/baseline.json` novo entra no commit. Se passar, guarde o relatório para o passo 9.

8. **Commit**
   - `git add` apenas dos arquivos da change (código, testes, `openspec/`), sem segredos nem artefatos. Siga o estilo das mensagens recentes (`git log`): frase curta imperativa, terminando com a atribuição Co-Authored-By exigida pelo ambiente.

9. **PR e CI**
   - `git push -u origin <branch>` e `gh pr create` contra `main`, com resumo do que mudou, resultado do verify, do code-review e dos testes de usuário (com o que não foi coberto), SUGGESTIONs pendentes e a tabela comparativa do benchmark (p95, req/s e pico de RAM por cenário contra o baseline, do relatório do passo 7); termine com a linha de atribuição do Claude Code.
   - Depois de abrir: `mcp__ccd_pr__get_status` e, se não reportar o PR, `bind_pr`.
   - Acompanhe o CI com `gh pr checks <pr> --watch`. CI vermelho = pare e mostre o log ao usuário; não "conserte até passar".
   - Devolva ao usuário o link do PR e o estado do CI. Não faça merge sem o usuário pedir.

## Regras

- Subagentes só escrevem testes, implementam, verificam e revisam; sync, archive, commit, push e PR são feitos por você, depois de tudo limpo.
- Nunca faça push em `main` nem force push.
- Qualquer dúvida, falha de teste, verify sujo, achado alto no review ou teste de usuário falho = parar e perguntar. Não tente "consertar até passar" sem o usuário.
- Termine informando: o que foi feito, resultado de verify / code-review / testes de usuário / reteste, **o que não foi coberto** (ex.: alvo mobile sem emulador) e o link do PR com o estado do CI.
