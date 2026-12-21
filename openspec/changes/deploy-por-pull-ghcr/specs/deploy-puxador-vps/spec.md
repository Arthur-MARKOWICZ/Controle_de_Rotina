## Purpose
Fazer a VPS detectar, implantar e, se preciso, reverter a versão mais nova de cada projeto, com conexões somente de saída, uma por vez e sem que a falha de um projeto afete os outros.

## ADDED Requirements

### Requirement: Detecção periódica de versão nova
O puxador MUST rodar por um timer a cada ~1 minuto e, para cada projeto configurado, comparar o conteúdo atual da tag `main` do pacote de deploy no GHCR com o último conteúdo implantado, e MUST agir somente quando forem diferentes.

#### Scenario: Nada novo
- **GIVEN** a tag `main` aponta para o mesmo conteúdo já implantado
- **WHEN** o timer dispara
- **THEN** nenhum container é tocado e a execução termina em poucos segundos

#### Scenario: Versão nova publicada
- **WHEN** a tag `main` passa a apontar para um commit novo
- **THEN** o puxador inicia o deploy desse commit na execução seguinte do timer

#### Scenario: GHCR inacessível
- **WHEN** a consulta ao GHCR falha ou expira
- **THEN** o puxador registra o erro, não altera nada e tenta de novo na próxima execução

### Requirement: Uma implantação por vez
O puxador MUST usar uma trava global para que apenas uma implantação rode por vez na VPS, e MUST NOT iniciar uma segunda execução enquanto a anterior não terminar.

#### Scenario: Dois projetos com versão nova
- **WHEN** Rotina e Gastos têm versão nova ao mesmo tempo
- **THEN** um é implantado até o fim e só depois o outro começa

#### Scenario: Execução anterior ainda rodando
- **WHEN** o timer dispara com uma execução em andamento
- **THEN** a nova execução sai sem fazer nada

### Requirement: Implantação com health check
Para implantar, o puxador MUST baixar as imagens e o pacote da versão, validar o compose, atualizar os containers do projeto sem rebuild e aguardar os health checks configurados do projeto antes de registrar a versão como atual.

#### Scenario: Deploy saudável
- **WHEN** os containers sobem e os health checks passam
- **THEN** `.current` passa a ser o novo SHA, `.previous` o anterior e as imagens além das 3 mais recentes são removidas

#### Scenario: Imagem ausente no GHCR
- **WHEN** alguma imagem da versão não pode ser baixada
- **THEN** os containers em execução não são alterados e o deploy é marcado como falho

#### Scenario: Compose inválido
- **WHEN** o compose do pacote não passa em `config --quiet`
- **THEN** nada é atualizado e o deploy é marcado como falho

### Requirement: Rollback automático sem laço
Se os health checks falharem depois da troca dos containers, o puxador MUST voltar para a versão registrada em `.current`, MUST marcar o SHA com falha para não tentá-lo de novo e MUST tentar apenas quando aparecer um SHA diferente.

#### Scenario: Health check falha
- **GIVEN** `.current` é `aaa` e o deploy de `bbb` falha no health check
- **THEN** os containers voltam para `aaa`, `.current` continua `aaa` e `bbb` fica marcado como falho

#### Scenario: Mesmo SHA falho
- **WHEN** o timer dispara de novo e a tag `main` ainda aponta para `bbb`
- **THEN** o puxador não tenta `bbb` outra vez

#### Scenario: Correção publicada
- **WHEN** um commit novo `ccc` passa a ser a tag `main`
- **THEN** o puxador tenta `ccc` normalmente

### Requirement: Isolamento entre projetos
A falha, o timeout ou a configuração inválida de um projeto MUST NOT impedir o puxador de verificar e implantar os demais, e cada implantação MUST ter limite de tempo.

#### Scenario: Gastos falha
- **WHEN** o deploy do Gastos falha ou estoura o tempo
- **THEN** o Rotina continua sendo verificado e implantado

#### Scenario: Configuração inválida de um projeto
- **WHEN** o arquivo de configuração de um projeto está inválido
- **THEN** esse projeto é pulado com erro registrado e os outros seguem

### Requirement: Segredos fora dos logs
O puxador MUST NOT escrever em log, em Deployments ou em métricas valores de `runtime.env`, tokens do GHCR ou do GitHub.

#### Scenario: Deploy com erro
- **WHEN** um deploy falha
- **THEN** a mensagem registrada não contém nenhum valor de variável de ambiente do projeto

### Requirement: Pull por digest conforme o pacote
O puxador MUST baixar cada imagem do projeto pelo digest listado em `IMAGENS.lock` do pacote (uma linha `<serviço>=<repo-ghcr>@sha256:<64hex>` por serviço) e MUST NOT baixar por tag móvel. Linha ausente, mal formada ou sem digest MUST tornar o pacote inválido.

#### Scenario: Pull por digest
- **WHEN** o pacote traz `backend=ghcr.io/o/controle-rotina-backend@sha256:<64hex>`
- **THEN** o puxador baixa exatamente essa referência e a etiqueta localmente como `controle-rotina-backend:<sha12>`

#### Scenario: IMAGENS.lock inválido
- **WHEN** falta um serviço, o digest não tem 64 hex ou a imagem não é do owner esperado
- **THEN** nada é baixado nem alterado e o pacote é recusado com erro claro

### Requirement: Recusa de downgrade
O puxador MUST comparar `VERSION_FULL` (40 hex) do pacote com o `.current_full` implantado pela API de compare do GitHub e MUST recusar implantar um commit que não seja descendente do atual.

#### Scenario: Pacote mais antigo na tag main
- **GIVEN** `.current_full` é o commit `bbb…` e a tag `main` do pacote passou a apontar para o ancestral `aaa…`
- **WHEN** o timer dispara
- **THEN** o puxador recusa, registra o motivo e não altera containers

#### Scenario: Commit descendente
- **WHEN** `VERSION_FULL` é descendente de `.current_full`
- **THEN** o deploy prossegue normalmente

#### Scenario: API de compare indisponível
- **WHEN** a consulta de compare falha ou expira
- **THEN** o puxador não implanta, não marca o SHA como falho e tenta no próximo ciclo

### Requirement: Falhas transitórias não marcam SHA como falho
Erros de rede, timeout, GHCR ou GitHub indisponíveis e `docker pull` interrompido MUST NOT criar `.falhou-<sha12>`; só falha determinística da versão (health check, compose inválido, imagem inexistente, hook com erro) marca o SHA.

#### Scenario: GHCR fora no meio do pull
- **WHEN** o pull é interrompido por erro de rede
- **THEN** nenhuma marca `.falhou-<sha12>` é criada, os containers seguem como estavam e a próxima execução tenta de novo

#### Scenario: Health check falho
- **WHEN** os health checks falham depois da troca
- **THEN** o SHA é marcado como falho (ver "Rollback automático sem laço")

### Requirement: Timeout com encerramento forçado
Cada implantação MUST rodar com limite de tempo e, ao estourá-lo, o puxador MUST encerrá-la (TERM e depois KILL, incluindo os processos filhos) e liberar a trava global.

#### Scenario: Implantação travada
- **WHEN** o `docker pull` ou o `compose up` não termina no limite
- **THEN** o processo é encerrado à força, a trava é liberada e os demais projetos seguem

### Requirement: Compose anterior guardado para o rollback
Antes de substituir o `compose.yaml` do projeto, o puxador MUST guardar o atual como `compose.yaml.prev`, e o rollback automático MUST usar esse arquivo com as imagens de `.current`.

#### Scenario: Compose mudou e o deploy falha
- **GIVEN** a versão nova alterou o `compose.yaml`
- **WHEN** o health check falha
- **THEN** o rollback sobe `.current` com o `compose.yaml.prev`, não com o compose da versão falha

### Requirement: Validação do runtime.env
Antes de agir, o puxador MUST validar o `runtime.env`: arquivo regular (não link), permissão `0600`, dono `deploy`, última linha `# fim` e todas as variáveis de `ENV_OBRIGATORIAS` não vazias. Qualquer falha MUST recusar o deploy sem tocar nos containers e MUST NOT escrever valores no log.

#### Scenario: runtime.env truncado
- **WHEN** o arquivo não termina com a linha sentinela `# fim`
- **THEN** o deploy é recusado e o erro cita só o motivo, sem valores

#### Scenario: Permissão frouxa
- **WHEN** o arquivo tem modo diferente de `0600`
- **THEN** o deploy é recusado

#### Scenario: Variável obrigatória vazia
- **WHEN** uma variável de `ENV_OBRIGATORIAS` está vazia
- **THEN** o deploy é recusado citando o nome da variável (nunca o valor)

### Requirement: Convivência com o deploy por SSH
Enquanto existir o marcador `/srv/controle-rotina/.deploy-ssh-ativo`, criado pelo deploy por SSH da fase de convivência, o puxador MUST recusar agir (mesmo em modo `agir`) e registrar o motivo. A virada MUST remover o marcador.

#### Scenario: Marcador presente
- **GIVEN** o deploy por SSH criou o marcador
- **WHEN** o puxador em modo `agir` encontra versão nova
- **THEN** não altera containers e registra que o SSH ainda está ativo

#### Scenario: Marcador removido na virada
- **WHEN** o marcador não existe e o modo é `agir`
- **THEN** o puxador implanta normalmente
