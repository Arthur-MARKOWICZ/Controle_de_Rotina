# Rollback de produção

Volta backend e frontend para a versão anterior em segundos, sem build, sem rede e sem o GitHub Actions. As imagens são `controle-rotina-{backend,frontend}:<sha12>` (SHA curto do commit); a VPS guarda as 3 mais recentes de cada.

## Comando (na VPS, usuário `deploy`)

```bash
/srv/controle-rotina/rollback.sh          # volta para a versão em .previous
/srv/controle-rotina/rollback.sh <sha12>  # volta para uma versão específica (ex.: a de 2 deploys atrás)
```

O script avisa sobre Flyway, confere as imagens, recria backend e frontend, repete os health checks e só então troca `.current` e `.previous`. O script descobre a versão **realmente em execução** pela imagem do container backend. Se um deploy falhou no health check (containers na versão nova, `.current` ainda na antiga), o alvo padrão é `.current`, a última versão boa, e o script avisa. Rodar de novo alterna entre as duas versões (roll-forward).

## Conferir a versão em execução

```bash
cat /srv/controle-rotina/.current /srv/controle-rotina/.previous
docker ps --format '{{.Names}} {{.Image}}'   # tags devem ser o SHA de .current
docker image ls controle-rotina-backend      # versões disponíveis para rollback
```

## Quando NÃO usar

Migrations Flyway já aplicadas **não são revertidas**. Se o deploy ruim trouxe migration que a versão antiga não entende (coluna removida/renomeada, constraint nova), o backend antigo pode não subir. Nesse caso corrija para frente (novo commit) ou restaure o banco (ver [backup-restore.md](backup-restore.md)). Migrations devem seguir expand/contract para manter o rollback viável.

## Se o health check falhar depois do rollback

O script termina com erro e deixa os containers na versão pedida, sem alterar o registro. Rode `rollback.sh <sha>` com uma versão sabidamente boa (veja `docker image ls controle-rotina-backend`). O tempo típico de um rollback é de 1 a 2 minutos; o teto do `compose up --wait` é 180 s e dos health checks 120 s.

## Limpeza única da tag `latest`

A VPS não recebe mais `latest`. Uma vez, depois do primeiro deploy versionado, remova as antigas: `docker image rm controle-rotina-backend:latest controle-rotina-frontend:latest`.

## Limitações

- O primeiro deploy após a introdução do versionamento não tem `.previous`: o rollback só existe a partir do segundo deploy (ou informando um SHA cuja imagem exista na VPS).
- Versão fora das 3 últimas (e que não seja a anterior) é removida; sem a imagem o script recusa o rollback sem tocar nos containers.
- Janela de ~1 min fora do ar durante o recreate, igual ao deploy normal.
- Falha de health check após o rollback deixa os containers na versão pedida e **não** altera `.current`/`.previous`; investigue ou rode `rollback.sh <sha>` de novo.

## `runtime.env`

O workflow manual `sincronizar-env` grava `/srv/controle-rotina/runtime.env` (modo 0600, escrita atômica) com as variáveis de produção, para o rollback recriar o backend sem o GitHub Actions. Contém segredos em repouso; o usuário `deploy` já lê os mesmos valores via `docker inspect`. Não copie nem versione este arquivo.

## Teste em produção

| Data | Versões (de -> para) | Resultado |
|---|---|---|
| _pendente_ | | Rodar após o segundo deploy versionado e registrar aqui (issue #148). |
