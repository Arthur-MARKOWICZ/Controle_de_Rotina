# benchmark-desempenho Specification

## Purpose
Define o benchmark local de desempenho do backend: o que é medido, como o resultado é comparado com um baseline versionado, quando a execução bloqueia e quem decide aceitar uma piora.

## Requirements

### Requirement: Execução local por um único comando
O projeto MUST oferecer um comando único que sobe a stack local, popula dados sintéticos fixos, aplica carga nos endpoints de planos, calendário, tarefas e hábitos e encerra a stack ao final, sem exigir instalação de ferramentas além do Docker. O benchmark MUST NOT rodar no CI.

#### Scenario: Execução completa
- **WHEN** o usuário ou a IA executa o comando de benchmark com o Docker disponível
- **THEN** a stack sobe, a carga é aplicada, o relatório é gerado e a stack é derrubada
- **AND** o comando termina com código 0 se nenhum limite foi violado

#### Scenario: Stack não sobe
- **GIVEN** o backend não fica saudável dentro do tempo limite
- **WHEN** o comando é executado
- **THEN** termina com código diferente de 0 indicando que a stack não subiu
- **AND** nenhum relatório de resultado é gravado como válido

### Requirement: Métricas coletadas
Cada execução MUST registrar, por cenário, latência p50, p95 e p99, requisições por segundo e taxa de erro, e, para o container do backend, pico de RAM e CPU média e de pico durante a carga.

#### Scenario: Relatório com todas as métricas
- **WHEN** a execução termina
- **THEN** o relatório traz as cinco métricas de requisição por cenário e as três de recurso do backend

#### Scenario: Cenário sem respostas
- **GIVEN** um cenário em que nenhuma requisição obteve resposta
- **WHEN** o relatório é gerado
- **THEN** o cenário é marcado como falho em vez de exibir métricas zeradas como se fossem boas

### Requirement: Relatório gravado em reports
Cada execução MUST gravar um relatório legível (`.md`) e outro estruturado (`.json`) em `reports/`, com data, versão do código (commit) e comparação com o baseline. Execuções no mesmo dia MUST NOT sobrescrever relatórios anteriores.

#### Scenario: Duas execuções no mesmo dia
- **WHEN** o benchmark roda duas vezes na mesma data
- **THEN** existem dois relatórios distintos em `reports/`

### Requirement: Baseline versionado e comparação
O baseline MUST ficar versionado no repositório e ser medido na mesma máquina que executa o benchmark. A execução MUST comparar cada métrica com o baseline e violar o limite quando: p95 de qualquer cenário piora mais de 30% e pelo menos 3 ms (`p95PisoMs`); requisições por segundo de qualquer cenário cai mais de 25%; pico de RAM passa de 85% do limite de memória do container ou de 30% acima do baseline; ou ocorre qualquer resposta 5xx ou qualquer erro (resposta diferente de 200, incluindo timeout). Um baseline em que o p95 ou as requisições por segundo de algum cenário, ou o pico de RAM, não sejam números finitos positivos MUST ser tratado como inválido. A atualização do baseline MUST recusar gravar uma medição com cenário falho, erro, 5xx ou pico de RAM acima de 85% do limite do container.

#### Scenario: Dentro da tolerância
- **GIVEN** um baseline com p95 de 100 ms em um cenário
- **WHEN** a execução mede p95 de 125 ms
- **THEN** o limite não é violado

#### Scenario: p95 acima do limite
- **GIVEN** um baseline com p95 de 100 ms
- **WHEN** a execução mede p95 de 131 ms
- **THEN** o limite é violado e o relatório indica cenário, valor medido, valor do baseline e percentual

#### Scenario: Piora pequena em valor absoluto
- **GIVEN** um baseline com p95 de 6 ms
- **WHEN** a execução mede p95 de 8,9 ms
- **THEN** o limite não é violado, apesar de a piora passar de 30%

#### Scenario: Valor exatamente no limite
- **GIVEN** um baseline com p95 de 100 ms
- **WHEN** a execução mede p95 de 130 ms
- **THEN** o limite não é violado

#### Scenario: Melhora
- **WHEN** todas as métricas são melhores que o baseline
- **THEN** a execução passa e o relatório mostra a melhora sem alterar o baseline

#### Scenario: Qualquer erro 5xx
- **WHEN** um cenário recebe pelo menos uma resposta 5xx
- **THEN** o limite é violado, mesmo com latência dentro da tolerância

#### Scenario: Erro sem 5xx
- **WHEN** um cenário recebe pelo menos um 4xx ou timeout
- **THEN** o limite é violado na métrica `erros`, com a taxa de erro medida

#### Scenario: Baseline com valor inválido
- **GIVEN** um baseline sem p95, req/s ou pico de RAM, ou com valor não numérico ou menor ou igual a zero
- **WHEN** a execução tenta comparar
- **THEN** termina com código diferente de 0 indicando baseline inválido

#### Scenario: Atualização recusada
- **GIVEN** uma medição com erro, 5xx, cenário falho ou RAM acima de 85% do limite
- **WHEN** o usuário pede para atualizar o baseline
- **THEN** o comando termina com código diferente de 0 e o arquivo de baseline não é modificado

#### Scenario: Baseline ausente ou malformado
- **GIVEN** o arquivo de baseline não existe ou não é JSON válido
- **WHEN** a execução tenta comparar
- **THEN** termina com código diferente de 0 indicando baseline ausente ou inválido
- **AND** o arquivo existente não é modificado

#### Scenario: Cenário novo sem baseline
- **GIVEN** um cenário que existe na execução mas não no baseline
- **WHEN** a comparação é feita
- **THEN** o cenário é reportado como "sem baseline" e a execução falha pedindo atualização do baseline pelo usuário

### Requirement: Confirmação antes de bloquear
Quando a primeira rodada viola apenas p95, req/s ou RAM, o comando MUST repetir a carga uma vez, em stack e banco novos, e MUST bloquear somente a violação (mesmo cenário e métrica) presente nas duas rodadas. 5xx, erros, cenário falho e cenário sem baseline MUST bloquear sem repetição; se surgirem só na segunda rodada, também bloqueiam. Sem violação na primeira rodada, não há segunda. Baseline ausente ou inválido termina sem repetição. Os dois relatórios MUST ficar em `reports/`, e o segundo MUST dizer o que foi confirmado e o que não se repetiu.

#### Scenario: Violação confirmada
- **WHEN** a mesma violação aparece nas duas rodadas
- **THEN** o comando termina com código 1

#### Scenario: Violação que não se repete
- **WHEN** a violação da primeira rodada não aparece na segunda
- **THEN** o comando termina com código 0 e o relatório a lista como não repetida

### Requirement: Violação bloqueia e devolve a decisão ao usuário
Quando um limite é violado (e confirmado, quando aplicável), o comando MUST terminar com código diferente de 0. O fluxo de entrega automatizado (`openspec-ship-change`) MUST executar o benchmark antes do push/PR, MUST parar ao receber falha, mostrar as violações ao usuário e esperar sua decisão (corrigir a regressão ou aceitar o novo valor). Nenhum agente MAY atualizar o baseline por conta própria.

#### Scenario: Regressão durante a entrega
- **GIVEN** uma change em fase de entrega cujo benchmark viola o limite de p95
- **WHEN** o fluxo recebe o código de saída diferente de 0
- **THEN** o fluxo para antes do push e do PR e apresenta as violações ao usuário

#### Scenario: Agente tenta atualizar o baseline
- **WHEN** uma violação ocorre e o usuário ainda não decidiu
- **THEN** `openspec/benchmark/baseline.json` permanece inalterado

#### Scenario: Usuário aceita o novo valor
- **WHEN** o usuário manda explicitamente aceitar o resultado como novo baseline
- **THEN** o baseline é substituído pelas métricas medidas e o commit da mudança o inclui

### Requirement: Resultado resumido no PR
Quando o benchmark passa, o PR aberto pelo fluxo de entrega MUST trazer no corpo um resumo comparativo (p95, req/s e pico de RAM por cenário contra o baseline).

#### Scenario: PR com benchmark limpo
- **WHEN** o fluxo abre o PR após benchmark sem violações
- **THEN** o corpo do PR contém a tabela comparativa

### Requirement: Dados e credenciais isolados
O benchmark MUST usar um banco descartável criado para a execução e um usuário de teste próprio, e MUST NOT tocar dados do banco de desenvolvimento do usuário nem de produção. Deve respeitar o rate limit de autenticação, criando um único usuário e reutilizando o token.

#### Scenario: Banco do desenvolvedor intacto
- **GIVEN** um banco de desenvolvimento com dados do usuário
- **WHEN** o benchmark roda e termina
- **THEN** os dados de desenvolvimento permanecem inalterados

#### Scenario: Rate limit de login
- **WHEN** o benchmark autentica
- **THEN** faz no máximo um cadastro e um login por execução, sem receber 429
