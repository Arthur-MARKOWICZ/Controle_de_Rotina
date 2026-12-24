# Tasks

## 1. Preferência (backend)

- [x] 1.1 `V47` com as duas colunas, campos em `Usuario` e updates no repositório; IT de migração: padrão desligado e update condicional de envio
- [x] 1.2 `PUT /me/resumo-email`, `resumoEmail` em `UsuarioResponse` e desligamento na troca de e-mail; IT com ≥ 7 cenários (ligar, desligar, repetir, corpo sem `ativo`, sem token, outro usuário intacto, troca de e-mail, troca só de nome), conferindo status, `$.title` e banco
- [x] 1.3 Incluir a opção na exportação (`Conta`); IT confere o campo
- [x] 1.4 Regenerar `contract/openapi.json` e os `schema.d.ts`; `ContratoOpenApiIT` e `./gradlew :shared:jvmTest` passam

## 2. Envio

- [x] 2.1 `enviarResumoDiario` no Resend e no Log; testes com stub: sucesso, 4xx, 500, timeout sem propagar, escape de HTML, limite de 10 atrasos, só blocos, só atrasos, aguardando aprovação, link de desligar e nada de conteúdo no log
- [x] 2.2 `ResumoEmailJob`; IT com `Clock` fixo: desligado, ligado, rodada repetida, lock ocupado, nada a enviar, virada de dia em BRT, sem provedor, falha isolada de um usuário e tarefas apagadas/concluídas/de outro fora dos atrasos

## 3. Frontend

- [x] 3.1 Função de API para a opção, com a matriz 2xx, 400, 401 com refresh, 404, 409, 500/timeout e HTML do proxy
- [x] 3.2 Card em `PerfilContaPage`; testar os cenários de `ui-resumo-email`; `npm run build` passa
- [x] 3.3 Citar o e-mail de resumo na página de privacidade; testes do front passam

## 4. Verificação

- [x] 4.1 Suítes com cobertura de backend, front e MCP; subir os limites da catraca para o novo piso
- [x] 4.2 Conferir a tela de conta no navegador em desktop e celular
- [ ] 4.3 Confirmar que produção tem `RESEND_API_KEY`, `MAIL_FROM`, `APP_BASE_URL` e domínio verificado; receber um resumo real
- [ ] 4.4 Rodar `infra/benchmark/benchmark.sh`; em violação, parar e mostrar o relatório
