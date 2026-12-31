# ui-habito-metrica Specification

## Purpose

Definir como web e Android criam hábitos por quantidade e registram o progresso do dia com um marcador rápido, mostrando com clareza quando a meta não foi cumprida por inteiro.

## Requirements

### Requirement: Escolha do tipo ao criar hábito
O formulário de criação de hábito MUST permitir escolher "Por tempo" ou "Por quantidade". "Por tempo" MUST mostrar a duração; "Por quantidade" MUST mostrar unidade e alvo diário e MUST esconder a duração. No modo editar o tipo MUST aparecer fixo, sem opção de troca.

#### Scenario: Criar hábito por quantidade
- **GIVEN** o formulário de novo hábito aberto
- **WHEN** o usuário escolhe "Por quantidade" e informa "páginas" e 20
- **THEN** o campo de duração não aparece e salvar envia `tipo` `METRICA`, `unidade` e `metaDiaria` sem `duracaoMinutos`

#### Scenario: Meta inválida no formulário
- **WHEN** o usuário deixa a meta vazia, 0 ou acima de 100000
- **THEN** o formulário mostra "Informe um alvo entre 1 e 100000." e não chama a API

#### Scenario: Erro do servidor
- **WHEN** o servidor responde 400 com `title` "Alvo diário inválido"
- **THEN** a mensagem do servidor é exibida e o formulário permanece preenchido

#### Scenario: Editar hábito existente
- **GIVEN** um hábito `METRICA` aberto para edição
- **THEN** o tipo aparece como informação fixa e unidade e meta podem ser editadas

### Requirement: Marcador rápido no card do dia
O card de um hábito `METRICA` elegível hoje MUST mostrar `valor/meta unidade` e botões de incremento (+1 e +5) e de desfazer (−1), sem timer, Iniciar nem "Concluir direto". Cada toque MUST atualizar o valor imediatamente e reverter se a API falhar.

#### Scenario: Tocar +5
- **GIVEN** o card "Ler" mostrando 12/20 págs
- **WHEN** o usuário toca +5
- **THEN** o card mostra 17/20 págs imediatamente e a API recebe `delta` 5

#### Scenario: Falha ao lançar
- **GIVEN** o card mostrando 12/20
- **WHEN** o usuário toca +1 e a API responde 500, timeout ou HTML do proxy
- **THEN** o card volta a 12/20 e um aviso de erro é exibido

#### Scenario: Desfazer no zero
- **GIVEN** o card mostrando 0/20
- **THEN** o botão −1 está desabilitado e nenhuma chamada é feita

#### Scenario: Toques rápidos
- **WHEN** o usuário toca +1 três vezes em sequência rápida
- **THEN** o valor final mostrado é o do servidor depois das três chamadas, sem pular nem duplicar

### Requirement: Marcador visual de parcial, completo e superou
O card, o calendário do dia, o histórico e a lista `/habitos` MUST distinguir `VAZIO`, `PARCIAL`, `COMPLETO` e `superou`, com texto além da cor (por exemplo "Parcial 12/20", "Alvo batido", "Superou +5") para ser legível sem depender de cor.

#### Scenario: Estado parcial
- **GIVEN** valor 12 e meta 20
- **THEN** o card exibe o marcador "Parcial" em destaque de atenção e a barra a 60%

#### Scenario: Meta batida e superada
- **GIVEN** valor 20 e depois 25 com meta 20
- **THEN** o card exibe "Alvo batido" com 20 e "Superou +5" com 25, com a barra limitada a 100%

#### Scenario: Sem lançamento
- **GIVEN** valor 0
- **THEN** o card exibe 0/20 sem marcador de parcial

### Requirement: XP visível no marcador
O card MUST mostrar o XP do dia do hábito e atualizá-lo a cada lançamento, inclusive quando diminui ao desfazer.

#### Scenario: XP muda com os toques
- **GIVEN** meta 20 e valor 10 com "+5 XP"
- **WHEN** o usuário toca +10
- **THEN** o card mostra "+10 XP"

#### Scenario: Desfazer
- **GIVEN** "+10 XP" com valor 20
- **WHEN** o usuário toca −1 até 10
- **THEN** o card mostra "+5 XP"

### Requirement: Valor exato do dia
O card MUST permitir tocar no valor para digitar o número exato do dia (≥ 0), para quando +1/+5 não bastam.

#### Scenario: Digitar valor
- **WHEN** o usuário toca no valor, digita 25 e confirma
- **THEN** a API recebe `valor` 25 e o card mostra 25/20 "Superou +5"

#### Scenario: Valor inválido
- **WHEN** o usuário digita vazio ou negativo
- **THEN** é exibido "Informe um número a partir de 0." e a API não é chamada

### Requirement: Histórico no detalhe do hábito de métrica
O detalhe de um hábito `METRICA` MUST listar os últimos 84 dias com `valor/meta`, estado e XP, com estado vazio e erro com "Tentar de novo".

#### Scenario: Dias parciais e completos
- **GIVEN** 12/20 na segunda e 25/20 na quarta
- **THEN** a lista mostra quarta com "Superou +5" antes de segunda com "Parcial"

#### Scenario: Sem registros
- **WHEN** o usuário abre o detalhe de um hábito sem lançamentos
- **THEN** a seção exibe "Nenhum registro ainda."

#### Scenario: Falha ao carregar
- **WHEN** a API responde 500 ou HTML do proxy
- **THEN** a seção exibe o erro com "Tentar de novo" e o restante do detalhe continua utilizável

### Requirement: Paridade no Android
O app Android MUST oferecer na tela de hábitos do dia o mesmo marcador rápido (+1, +5, −1, valor exato), o mesmo estado visual e o mesmo XP, usando os mesmos endpoints, e MUST tolerar a resposta de hábito `TEMPO` sem os campos novos.

#### Scenario: Lançar no celular
- **GIVEN** o hábito "Flexões" com 30/50 no app
- **WHEN** o usuário toca +10
- **THEN** o app mostra 40/50 e a web, ao recarregar, mostra 40/50

#### Scenario: Sem conexão
- **WHEN** o usuário toca +1 sem rede
- **THEN** o valor volta ao anterior e o app informa que não foi possível registrar

### Requirement: Contador de quantidade na lista /habitos
Na lista `/habitos`, o card de um hábito `METRICA` ativo e presente em `/habitos/do-dia` MUST mostrar o mesmo marcador rápido da Home: valor/meta, barra, estado, XP, −1, +1, +5 e valor exato. O contador MUST ficar em uma linha própria, MUST continuar após a meta e MUST NOT criar `<li>` dentro de `<li>`. Pausados, excluídos e fora do dia MUST NOT mostrar o contador. A Home e o Calendário MUST manter o comportamento atual.

#### Scenario: Lançar pela lista de hábitos
- **GIVEN** `/habitos` com "Ler" (`METRICA`, meta 20) mostrando 12/20
- **WHEN** o usuário toca +5
- **THEN** o card mostra 17/20 imediatamente e a API recebe `delta` 5

#### Scenario: Meta batida continua editável
- **GIVEN** "Ler" com 20/20 e selo "Alvo batido"
- **THEN** o contador continua visível, e +1 leva a 21/20 com "Superou +1"

#### Scenario: Primeiro lançamento e sequência
- **GIVEN** "Ler" com 0/20 e sequência 3
- **WHEN** o usuário toca +1 e a API confirma
- **THEN** o card mostra 1/20, "Parcial" e "Sequência 4", sem "✓ Feito hoje"

#### Scenario: Falha ao lançar
- **WHEN** o usuário toca +1 e a API falha
- **THEN** o card volta ao último valor confirmado e um aviso de erro é exibido

#### Scenario: Pausado ou fora do dia
- **WHEN** o card é de um hábito `METRICA` pausado, ou ativo mas ausente do `do-dia`
- **THEN** não há contador; o pausado mostra "Reativar"

#### Scenario: Teclado e foco
- **WHEN** o usuário abre o valor exato e pressiona Esc
- **THEN** o formulário fecha sem alterar o valor e o foco volta ao botão do valor
- **WHEN** o usuário aciona −1 e o valor chega a 0
- **THEN** −1 fica desabilitado e o foco vai para +1

#### Scenario: Anúncio ao leitor de tela
- **WHEN** o usuário toca +1 três vezes em sequência rápida e a fila termina
- **THEN** uma região `aria-live="polite"` anuncia uma vez o valor final, por exemplo "Ler: 3 de 20 páginas. Parcial. 2 XP hoje."
