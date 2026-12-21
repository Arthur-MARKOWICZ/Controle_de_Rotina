## Purpose
Manter o `runtime.env` de cada projeto na VPS, fora do ciclo de deploy por pull, com um caminho controlado para atualizá-lo quando um segredo mudar.

## ADDED Requirements

### Requirement: Env de produção vive na VPS
O deploy por pull MUST ler as variáveis de produção do `runtime.env` do projeto na VPS e MUST NOT depender dos secrets do GitHub no momento do deploy.

#### Scenario: Deploy sem tocar nos secrets
- **WHEN** o puxador implanta uma versão nova
- **THEN** usa o `runtime.env` existente e o deploy conclui sem acessar o GitHub Secrets

#### Scenario: runtime.env ausente
- **WHEN** o arquivo não existe
- **THEN** o deploy é recusado com erro claro e os containers em execução não são alterados

### Requirement: Sincronização manual do env
Cada projeto MUST ter um workflow acionado manualmente que grave o `runtime.env` na VPS a partir dos secrets do GitHub, com as mesmas validações do deploy atual, escrita atômica, permissão restrita e repetição da conexão em caso de timeout.

#### Scenario: Segredo rotacionado
- **WHEN** o workflow é acionado depois de alterar um secret
- **THEN** o `runtime.env` na VPS contém o valor novo e o arquivo antigo foi substituído de forma atômica

#### Scenario: Valor inválido
- **WHEN** algum valor contém quebra de linha ou formato inválido
- **THEN** o workflow falha antes de enviar e o `runtime.env` da VPS não muda

#### Scenario: Conexão falha
- **WHEN** a conexão SSH não responde
- **THEN** o workflow tenta de novo algumas vezes antes de falhar e o arquivo da VPS permanece como estava

### Requirement: Gravação do env com verificação de integridade
O `runtime.env` gerado MUST terminar com a linha sentinela `# fim`. A gravação remota MUST: remover um `runtime.env.new` antigo, escrever com `umask 077`, aplicar `chmod 0600`, conferir no remoto que a última linha é `# fim` e só então substituir o `runtime.env` por `mv` atômico. Se a conferência falhar, o arquivo anterior MUST permanecer e o `.new` MUST ser removido. O deploy por SSH da convivência MUST gravar a mesma sentinela.

#### Scenario: Envio truncado
- **WHEN** o fluxo chega cortado ao remoto e não contém `# fim`
- **THEN** o envio falha, o `runtime.env` anterior fica intacto e não sobra `.new`

#### Scenario: Lixo de uma falha anterior
- **WHEN** existe um `runtime.env.new` de uma tentativa interrompida
- **THEN** é removido antes de escrever e o resultado contém só o conteúdo novo

#### Scenario: Permissão
- **WHEN** o envio conclui
- **THEN** o `runtime.env` tem modo `0600`

### Requirement: Sincronização só na main e sem disputar com o deploy
O workflow de sincronização MUST executar somente em `refs/heads/main` e MUST usar grupo de concorrência próprio, para não cancelar um deploy pendente.

#### Scenario: Disparo fora da main
- **WHEN** o workflow é disparado em outra branch
- **THEN** o job não executa e nenhum secret é lido
