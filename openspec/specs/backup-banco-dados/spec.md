# backup-banco-dados Specification

## Purpose

Garante que os dados do Postgres de produção possam ser recuperados de forma seletiva após erro humano ou migration ruim, com cópias diárias na VPS e fora dela, e prova de que o restore funciona.

## Requirements

### Requirement: Dump diário automático
O sistema SHALL gerar, uma vez por dia às 03:00 de America/Sao_Paulo, um dump lógico completo do banco da aplicação em formato custom (`pg_dump -Fc`) nomeado `AAAA-MM-DD.dump`.

#### Scenario: Execução normal
- **WHEN** o horário agendado é atingido com o Postgres saudável
- **THEN** existe `AAAA-MM-DD.dump` do dia em `/srv/backups/controle-rotina` e o serviço termina com sucesso

#### Scenario: VPS desligada no horário
- **GIVEN** a VPS estava desligada às 03:00
- **WHEN** a VPS volta a ligar
- **THEN** o backup do dia é executado no boot

### Requirement: Dump nunca fica truncado
O sistema SHALL escrever o dump em arquivo temporário e só renomeá-lo para o nome final se `pg_dump` terminar com sucesso.

#### Scenario: pg_dump falha
- **WHEN** `pg_dump` termina com código diferente de zero
- **THEN** nenhum arquivo `.dump` novo é criado, o temporário é removido e o serviço termina com erro

#### Scenario: Dump anterior preservado
- **GIVEN** existe o dump de ontem
- **WHEN** o backup de hoje falha
- **THEN** o dump de ontem permanece intacto

#### Scenario: Execução concorrente
- **GIVEN** outro backup já está em andamento
- **WHEN** uma nova execução é iniciada
- **THEN** ela termina com erro e mensagem clara, sem tocar o temporário da primeira e sem deixar temporário próprio

### Requirement: Retenção de 15 dumps na VPS
O sistema SHALL manter apenas os 15 dumps mais recentes em `/srv/backups/controle-rotina`.

#### Scenario: Excedeu o limite
- **GIVEN** a pasta contém 15 dumps
- **WHEN** um novo dump é concluído com sucesso
- **THEN** o dump mais antigo é removido e restam 15

#### Scenario: Falha não apaga histórico
- **WHEN** o backup do dia falha
- **THEN** nenhum dump antigo é removido

### Requirement: Cópia off-site no Google Drive
O sistema SHALL copiar cada dump concluído para uma pasta dedicada do Google Drive e manter ali os dumps dos últimos 15 dias (após pausa nos backups pode haver menos de 15), apagando definitivamente (sem lixeira) os mais antigos que isso.

#### Scenario: Cópia concluída
- **WHEN** o dump do dia é gerado
- **THEN** o mesmo arquivo existe na pasta do Drive

#### Scenario: Retenção no Drive
- **GIVEN** a pasta do Drive contém dumps com mais de 15 dias
- **WHEN** a rotina termina a cópia
- **THEN** esses dumps são apagados sem passar pela lixeira

### Requirement: Falha de backup é visível
O sistema SHALL terminar com erro, visível no estado do serviço agendado, quando o dump do dia não existir na VPS ou no Drive ao fim da execução.

#### Scenario: Token do Drive expirado
- **WHEN** o `rclone` não consegue autenticar no Drive
- **THEN** o serviço termina com erro e o dump local do dia é mantido

#### Scenario: Dia sem dump
- **WHEN** a verificação final não encontra o dump do dia no Drive
- **THEN** o serviço termina com erro

### Requirement: Restore verificável
O sistema SHALL fornecer um procedimento que restaura um dump em um Postgres descartável, sem tocar o banco de produção, e confere que as tabelas principais têm linhas.

#### Scenario: Restore bem-sucedido
- **WHEN** `restore.sh` é executado com um dump válido
- **THEN** o banco descartável é populado, a contagem de linhas das tabelas conferidas é exibida e o script termina com sucesso

#### Scenario: Dump inválido
- **WHEN** `restore.sh` recebe um arquivo corrompido ou inexistente
- **THEN** o script termina com erro e não altera o banco de produção

### Requirement: Procedimento documentado
O sistema SHALL ter em `docs/deploy/backup-restore.md` o passo a passo de configuração do Drive, instalação na VPS, backup manual e restore.

#### Scenario: Comandos executáveis
- **WHEN** um operador segue o documento em uma VPS nova
- **THEN** consegue ativar o timer e restaurar um dump sem consultar outra fonte
