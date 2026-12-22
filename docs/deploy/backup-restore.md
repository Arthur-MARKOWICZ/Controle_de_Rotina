# Backup diário do Postgres (dump local + Google Drive)

Rotina: `infra/backup/backup.sh` roda às 03:00 BRT (timer systemd do usuário `deploy`), gera `AAAA-MM-DD.dump`
(`pg_dump -Fc`) em `/srv/backups/controle-rotina`, mantém os 15 mais recentes e copia para a pasta
`controle-rotina-backups` do Google Drive (dumps dos últimos 15 dias). Se o dump do dia não estiver no Drive ao final, o serviço
termina com erro. Alerta ativo: issue #149.

O workflow manual `instalar-backup.yml` (Actions → *Instalar backup diário na VPS*; o deploy normal não o executa) copia os scripts para `/srv/controle-rotina/backup/` e instala as units, mas **não** ativa o
timer nem toca em `/srv/backups/.rclone.conf`.

## 1. App OAuth no Google (uma vez)

1. Google Cloud Console, novo projeto, ative a **Google Drive API**.
2. Tela de consentimento OAuth: tipo Externo, escopo `https://www.googleapis.com/auth/drive.file`.
3. **Publique o app em "In production"**. Em "Testing" o refresh token expira em 7 dias.
4. Credenciais, "ID do cliente OAuth", tipo **App para computador**. Anote `client_id` e `client_secret`.

## 2. Autorizar o rclone (no seu PC)

```bash
rclone authorize "drive" "<client_id>" "<client_secret>" --drive-scope drive.file
```

Faça login no navegador; o comando imprime um JSON de token. Copie-o.

## 3. VPS (uma vez, como `deploy`)

```bash
sudo install -d -o deploy -g deploy -m 0750 /srv/backups /srv/backups/controle-rotina   # precisa de sudo
command -v rclone || sudo apt-get install -y rclone
umask 077
cat > /srv/backups/.rclone.conf <<'CONF'
[gdrive]
type = drive
client_id = <client_id>
client_secret = <client_secret>
scope = drive.file
root_folder_id =
token = <JSON do passo 2>
CONF
chmod 600 /srv/backups/.rclone.conf
RCLONE_CONFIG=/srv/backups/.rclone.conf rclone lsd gdrive:        # deve listar sem erro

sudo loginctl enable-linger deploy
export XDG_RUNTIME_DIR=/run/user/$(id -u)
systemctl --user daemon-reload      # após o instalar-backup já ter copiado as units
systemctl --user enable --now controle-rotina-backup.timer
systemctl --user list-timers controle-rotina-backup.timer
```

Fallback se o systemd de usuário não funcionar: cron do `deploy` com
`0 3 * * * TZ=America/Sao_Paulo /srv/controle-rotina/backup/backup.sh`.

## 4. Backup manual e verificação

```bash
systemctl --user start controle-rotina-backup.service    # ou: /srv/controle-rotina/backup/backup.sh
systemctl --user status controle-rotina-backup.service   # "failed" = backup falhou
journalctl --user -u controle-rotina-backup.service -n 50
ls -lh /srv/backups/controle-rotina
RCLONE_CONFIG=/srv/backups/.rclone.conf rclone lsf gdrive:controle-rotina-backups
```

Se já houver um backup rodando (ex.: manual durante o timer), a segunda execução sai com erro "já há um backup em andamento" (exit 1) sem tocar a primeira; espere terminar e rode de novo.

## 5. Restore

Restaura em um Postgres descartável (container próprio, sem porta publicada, sem credenciais de produção) e
confere que `usuario` e `tarefa` têm linhas:

```bash
/srv/controle-rotina/backup/restore.sh /srv/backups/controle-rotina/AAAA-MM-DD.dump
```

Saída esperada: `usuario: N linhas`, `tarefa: N linhas`, `>>> Restore verificado.` e exit 0. Arquivo
inexistente/corrompido ou tabela vazia: exit 1. Para restaurar de fato em produção, use este mesmo dump com
`pg_restore --clean --if-exists --no-owner` manualmente, com a aplicação parada, após validar com o script.

Para baixar um dump do Drive: `RCLONE_CONFIG=/srv/backups/.rclone.conf rclone copyto gdrive:controle-rotina-backups/AAAA-MM-DD.dump ./`.

## 6. Reautorizar o token (revogado/expirado)

Sintoma: serviço `failed` com erro de autenticação do rclone (o dump local continua sendo gerado). Repita o
passo 2 e substitua a linha `token = ...` em `/srv/backups/.rclone.conf` (mantenha modo 600).

## Testes dos scripts

`infra/backup/test.sh` roda backup e restore com `docker`/`rclone` simulados (não precisa de Docker nem rede).

## Riscos

O dump contém dados pessoais (LGPD) e fica em Drive pessoal sem criptografia do lado do cliente (evolução: `rclone crypt`).
Backup na mesma VPS não protege contra perda dela; por isso a cópia off-site. Perda máxima: 24 h.
