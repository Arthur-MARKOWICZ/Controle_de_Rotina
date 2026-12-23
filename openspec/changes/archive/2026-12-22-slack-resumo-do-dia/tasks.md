# Tasks

## 1. Base

- [x] 1.1 Mover `TokenCifrador` para `integracao` recebendo a chave no construtor, com o Google criando o seu; verificar com os testes atuais de cifra e Google passando
- [x] 1.2 Criar `SlackProperties` (`app.slack`, tudo ou nada) e o cifrador do Slack, ligar em `application.yml`; testar vazio, parcial, chave inválida e completo, sem segredo no `toString`
- [x] 1.3 Criar `V41__slack_conexao.sql`, entidade e repositório; IT de migração cobrindo unicidade por usuário, cascata da conta e update condicional de `ultimo_envio`

## 2. Conexão e destino (backend)

- [x] 2.1 Criar `SlackClient` (`oauth.v2.access`, `chat.postMessage`) com timeouts; testar com stub: sucesso, `ok:false`, 429, 500, timeout, JSON inválido e resposta sem `authed_user`/`team`
- [x] 2.2 Criar service, controller e exceções de status, instalar, conectar, destino e desconectar; IT com ≥ 7 cenários por endpoint com lógica, conferindo status, `$.title` e que o banco não muda nos erros, incluindo ID de usuário como canal
- [x] 2.3 Incluir a conexão na exportação de dados; IT confere os campos e a ausência de credencial

## 3. Envio diário

- [x] 3.1 Criar o formatador e `slackResumoExemplo.txt`; testes de igualdade com o arquivo, aguardando aprovação, escape de `<!channel>` e `&`, quebra de linha, hábito e durações abaixo e acima de 1h
- [x] 3.2 Criar o job das 07:00 BRT com lock e `Clock` fixo; testar rodada repetida, lock ocupado, dia sem blocos, virada de dia em BRT, revogação, erro de canal e falha isolada de um usuário

## 4. Contrato e frontend

- [x] 4.1 Regenerar `contract/openapi.json` e os `schema.d.ts` do front e do MCP; verificar com `ContratoOpenApiIT`
- [x] 4.2 Criar `integracaoSlackApi.ts`; testes com a matriz 2xx, 400, 401 com refresh, 404, 409, 500/timeout e HTML do proxy
- [x] 4.3 Criar `SlackIntegracaoCard` conforme a opção 5 e `SlackRetornoPage`, com rotas, item no menu de integrações e classes em `integracoes.css`; testar os cenários de `ui-slack`
- [x] 4.4 Atualizar a página de privacidade e o comentário de `/integracoes` no `nginx.conf`; verificar com os testes do front e `npm run build`

## 5. Deploy

- [x] 5.1 Adicionar `APP_SLACK_*` em `.env.example`, `docker-compose.yml`, `montar-env.sh` e `sincronizar-env.yml`; verificar que a API sobe com e sem as variáveis
- [ ] 5.2 Documentar no README a criação do app no Slack (escopo, redirect, aba de mensagens, variáveis); verificar seguindo os passos em um workspace real e conferir DM, canal com `/invite`, teste, envio e desconexão

## 6. Verificação

- [x] 6.1 Rodar as suítes com cobertura do backend, front e MCP e subir os limites da catraca para o novo piso
- [x] 6.2 Conferir o card no navegador em desktop e celular, comparando com a opção 5
- [x] 6.3 Rodar `infra/benchmark/benchmark.sh`; em violação, parar e mostrar o relatório

## Workflow follow-up

- A issue #218 continua aberta após esta change: o comando `/rotina add` e a validação da assinatura ficam para a segunda.
