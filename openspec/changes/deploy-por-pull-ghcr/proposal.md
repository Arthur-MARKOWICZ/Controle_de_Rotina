## Why

O deploy do Controle de Rotina e o do Controle de Gastos constroem as imagens no runner do GitHub e as empurram para a VPS por SSH. A conexão de entrada do runner para a VPS perde pacotes de forma intermitente: em 21/12 o Rotina falhou 6 vezes com `ssh: connect … Connection timed out` e o Gastos teve 4 falhas iguais em 11 dias (outros projetos da VPS, que só usam SSH para comandos curtos, não mostraram o problema). Nesses momentos a VPS estava ociosa e respondia a cada pedido de conexão; a perda acontece no caminho de rede, fora do nosso controle. Reforçar o SSH (retries, outra porta) não resolveu. A saída é a VPS buscar a imagem pronta, com conexão de saída, que já funciona.

## What Changes

- **Publicação:** o CI de Rotina e Gastos constrói as imagens, publica no GHCR (`<sha12>` e `main`) e publica um pacote de deploy (compose e scripts do projeto). O workflow deixa de abrir SSH para implantar.
- **Puxador na VPS:** um script com timer do systemd (no repositório `vps-infra`) consulta o GHCR a cada minuto e, quando há versão nova de um projeto, baixa, atualiza os containers, confere a saúde e registra a versão. Falha no health check volta sozinha para a versão anterior e não é repetida em loop. Um projeto por vez, uma falha não bloqueia o outro.
- **Resultado visível:** o puxador informa o resultado ao GitHub (Deployments) e expõe a última falha ao Prometheus/Alertmanager que já rodam na VPS.
- **Env de produção:** `runtime.env` passa a viver na VPS; um workflow manual (`workflow_dispatch`) o sincroniza a partir dos secrets do GitHub, com retries, quando um segredo mudar.
- **Gastos passa a ter versão e rollback:** hoje só usa a tag `latest`; adota tags por commit, retenção das 3 últimas e rollback, como o Rotina.
- **Migração em fases**, com os dois mecanismos convivendo até o puxador provar que funciona; Rotina é o piloto, Gastos vem depois.

**BREAKING:** o deploy deixa de ser síncrono com o merge (acontece até ~1–2 min depois) e o resultado deixa de aparecer na aba Actions do commit; passa a aparecer em Deployments e no Alertmanager.

## Capabilities

### New Capabilities
- `deploy-publicacao-ghcr`: o CI publica imagens versionadas e o pacote de deploy no GHCR, sem SSH.
- `deploy-puxador-vps`: a VPS detecta e implanta versões novas com health check, rollback automático e serialização entre projetos.
- `deploy-resultado`: o resultado de cada deploy chega ao GitHub e ao alerta da VPS.
- `deploy-env-producao`: o `runtime.env` de cada projeto vive na VPS e é sincronizado sob demanda.

### Modified Capabilities
- `deploy-rollback`: a exigência de imagens versionadas por commit passa de "construir, enviar e executar" para "construir, publicar no GHCR e executar na VPS".

## Impact

- **Repositórios:** `controle_rotina` (workflow `deploy.yml`, `infra/deploy`, novo workflow de env), `controle_gastos` (equivalente, executado em worktree separada e com o próprio change e ADR exigidos por seu `AGENTS.md`) e `vps-infra` (script, units e configuração do puxador, regra de alerta).
- **VPS:** novo timer de usuário, credencial só de leitura do GHCR e token do GitHub para registrar o resultado.
- **GitHub:** pacotes no GHCR, novo secret/variável de publicação, remoção gradual dos secrets `DEPLOY_*` do deploy.
- **Fora do escopo:** Caminho_de_Fe, game-tracker e Controle-horas (não apresentaram o problema e já publicam no GHCR).
