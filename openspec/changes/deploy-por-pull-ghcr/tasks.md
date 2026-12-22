## 0. Regras de execução (leia antes de aplicar)

- Esta change atravessa três repositórios: `vps-infra`, `controle_rotina` (este) e `controle_gastos`.
- **Gastos:** o grupo 4 MUST ser executado **dentro do repositório do Controle de Gastos**, em uma **worktree nova** (por exemplo `controle_gastos-worktrees/deploy-pull-ghcr`, a partir de `origin/main`), sem tocar no checkout principal, que está com trabalho em andamento (`fix/dashboard-test-flaky`, com alterações não commitadas), nem nas outras worktrees. Os trabalhos devem ser feitos por **subagentes**, seguindo o `AGENTS.md` e as skills do próprio Gastos (`.agents/skills`, `.cursor/skills/openspec-*`): abrir o próprio change em `openspec/changes/` com `/openspec-propose`, escrever o ADR em `docs/decisions/` (mudança de arquitetura de deploy), usar TDD e rodar `/openspec-verify-change` antes de arquivar.
- **Regra do Gastos:** não commitar nem dar push sem ordem direta do usuário. Em qualquer repositório, não fazer merge sem pedido do usuário.
- Ordem: grupos 1 → 2 → 3 (Rotina como piloto) → 4 (Gastos) → 5 (limpeza).

## 1. vps-infra: puxador (repositório `vps-infra`)

- [ ] 1.1 Criar `deploy-pull/puxar-deploys.sh` com consulta por digest ao GHCR, `flock` global, limite de tempo por projeto e isolamento entre projetos. Verificar: testes em Bash (bats ou `test.sh`) com `docker` simulado cobrindo nada novo, versão nova, GHCR fora, projeto com configuração inválida e segunda execução concorrente (≥7 cenários).
- [ ] 1.2 Implementar a implantação com health check, registro `.current/.previous`, retenção das 3 últimas imagens e rollback automático com marca `.falhou-<sha>` (reaproveitar a lógica de `registrar-versao.sh` e `rollback.sh` do Rotina). Verificar: testes de deploy saudável, health falho com rollback, mesmo SHA falho não repetido, SHA novo tentado, imagem ausente e compose inválido.
- [ ] 1.3 Modo `observar` (apenas registra o que faria) e modo `agir`, por projeto. Verificar: teste confirma que `observar` nunca chama `compose up`.
- [ ] 1.4 Resultado: chamada à API de Deployments e arquivo `.prom` do textfile collector; regra de alerta em `observabilidade/prometheus/alerts.yml`. Verificar: teste do corpo da chamada sem segredos e `promtool check rules` nas regras.
- [ ] 1.5 Units `puxar-deploys.service` e `puxar-deploys.timer` (usuário `deploy`, 60 s) e documentação de instalação, credencial de leitura do GHCR e token do GitHub (`0600`). Verificar: `systemd-analyze verify` e instalação anotada no README.
- [ ] 1.6 Configuração do Rotina em modo `observar`. Verificar: na VPS, `journalctl --user -u puxar-deploys` mostra a consulta sem alterar containers.

## 2. controle_rotina: publicar no GHCR

- [x] 2.1 Alterar `deploy.yml`: depois do deploy por SSH, publicar as imagens (`<sha12>` e `main`) e o pacote no GHCR com `infra/deploy/publicar-ghcr.sh` (`continue-on-error` + aviso, `:main` só no topo da `main`, pacote imutável, `docker logout` em trap, dono derivado, job só em `refs/heads/main`, marcador `.deploy-ssh-ativo`, sentinela `# fim` no env do SSH, `runtime.env.new` com nome único no SSH e no `enviar-env.sh`, retry de login/push, `timeout-minutes: 10`, `if: !cancelled()` + build/validação com sucesso + main (publica mesmo com SSH falho), `ls-remote` com falha = erro, sem re-empurrar imagens `:sha12` existentes; texto do "não encontrado" do GHCR a confirmar no 1º run real). Verificar: cenários de `infra/deploy/test.sh` (feito); falta um merge real publicar as 3 imagens e `:main` apontar para o commit (depende de rodar no GitHub).
- [x] 2.2 Pacote de deploy `controle-rotina-deploy` com `compose.yaml`, `VERSION`, `VERSION_FULL`, `IMAGENS.lock`, `registrar-versao.sh`, `rollback.sh` e `deploy-hook.sh`, e `LABEL ...image.source` nos 3 Dockerfiles. Verificar: `infra/deploy/test.sh` cobre hook, conteúdo do pacote e lock (feito); extração com `docker create`/`cp` de um pacote real ainda não verificada.
- [x] 2.3 Workflow `sincronizar-env.yml` (`workflow_dispatch`, só na `main`, grupo de concorrência próprio) com as validações atuais, `montar-env.sh` emitindo `# fim`, `enviar-env.sh` (escrita atômica `0600` verificada no remoto, repetição só com ssh 255). Verificar: `infra/deploy/test.sh` (feito); execução real contra a VPS pendente.
- [x] 2.4 Ligar o puxador do Rotina em `agir` e remover os passos de SSH, `docker load` e envio de scripts do `deploy.yml`. Feito: `deploy.yml` sem SSH/scp/docker save-load, publicação fatal, marcador removido; backup diário passou para o workflow manual `instalar-backup.yml` (`infra/deploy/instalar-backup.sh`). Verificar: `infra/deploy/test.sh` (feito); falta o deploy real pela fila do puxador (Deployment `success`, containers na versão nova, `.current` atualizado), junto da 2.5 e de `rm /srv/controle-rotina/.deploy-ssh-ativo` + `MODO=agir` na VPS.
- [ ] 2.5 Teste de falha: publicar uma versão com health check quebrado em ambiente controlado. Verificar: rollback automático, Deployment `failure`, alerta disparado e SHA não repetido.

## 3. controle_rotina: finalizar

- [x] 3.1 Atualizar `docs/deploy/publicacao-ghcr.md` com o fluxo, o disparo manual, estados `.falhou-<sha>`/`.digest-falhou`, modos `observar`/`agir`, ordem de configuração, marcador, rollback do puxador e as configurações manuais no GitHub. Verificar: leitura contra o que foi implementado (o lado do puxador segue o contrato v2; conferir com o `vps-infra` ao integrar).
- [ ] 3.3 Configurações manuais no GitHub (pacotes só com este repositório em `Write` e privados, environment `production` com Deployment branches = `main`, branch protection). Verificar: conferido na interface do GitHub.
- [x] 3.4 Tornar a publicação fatal e remover o marcador `.deploy-ssh-ativo` na virada (junto da 2.4). Verificar: o job falha se a publicação falhar e o puxador age.
- [ ] 3.2 Rodar `mvn test`, `npm run test:coverage`, `npm run build` e `openspec validate`. Verificar: todos verdes.

## 4. controle_gastos: executar na worktree do Gastos, por subagentes

- [ ] 4.1 Criar a worktree separada do Gastos e abrir o change e o ADR do Gastos conforme o `AGENTS.md` dele. Verificar: `openspec validate` do Gastos e ADR em `docs/decisions/`.
- [ ] 4.2 Versionar as imagens do Gastos por SHA (backend e web) e publicar no GHCR (`<sha12>` e `main`), mais o pacote de deploy com compose e hooks (`compose.yaml.next`, nginx e ajuste do Postgres, se necessários). Verificar: `infra/test-production-config.sh` e testes do pacote.
- [ ] 4.3 Workflow `sincronizar-env.yml` do Gastos. Verificar: validação com valor inválido e execução real.
- [ ] 4.4 Configuração do Gastos no puxador (`vps-infra`), primeiro em `observar` e depois em `agir`; remover os passos de SSH do `deploy.yml` do Gastos. Verificar: deploy pelo puxador, Deployment `success`, rollback automático testado.
- [ ] 4.5 `/openspec-verify-change` independente no Gastos e testes do projeto. Verificar: sem CRITICAL, suítes verdes.

## 5. Limpeza

- [ ] 5.1 Remover os secrets `DEPLOY_*` não usados dos dois repositórios e documentar o que sobrou (apenas para `sincronizar-env`). Verificar: um deploy normal e um `sincronizar-env` seguem funcionando.
- [ ] 5.2 Medir por 2 semanas: falhas de deploy, tempo entre merge e produção, e se algum timeout de SSH reaparece (só deveria afetar o `sincronizar-env`). Verificar: anotar o resultado no change antes de arquivar.
