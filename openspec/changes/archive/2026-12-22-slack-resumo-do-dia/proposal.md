# Proposal

## Why

O plano do dia só existe dentro do app: quem não o abre de manhã não sabe o que fazer (issue #218). Levar o resumo ao Slack coloca o plano onde o usuário já está.

## What Changes

- Conectar a conta a um workspace do Slack por OAuth e desconectar pela tela de Integrações.
- Escolher o destino do resumo: mensagem direta (padrão) ou um canal digitado. Salvar o destino envia uma mensagem de teste; se o envio falhar, o destino anterior é mantido.
- Envio diário às 07:00 (America/Sao_Paulo) do plano do dia: blocos em ordem, com título e duração, e aviso quando o plano aguarda aprovação. Dia sem blocos não envia nada.
- Card do Slack em `/perfil/integracoes`, com os controles ao lado de um exemplo da mensagem (opção 5 do comparativo de UI).
- Conexão do Slack na exportação de dados e na página de privacidade.

Fora do escopo: comando `/rotina add` e validação da assinatura do Slack (segunda change, que fecha a issue); horário de envio configurável; lista de canais para escolher; reenvio de um dia perdido.

## Capabilities

### New Capabilities
- `integracao-slack`: conexão com o Slack, destino, envio diário do resumo do plano e desconexão.
- `ui-slack`: card do Slack em Integrações, retorno do OAuth e prévia da mensagem.

### Modified Capabilities
<!-- Nenhuma. -->

## Impact

- **Backend**: novo pacote `integracao/slack`; migração `V41`; `TokenCifrador` deixa de depender só da configuração do Google; `ExportService`.
- **API**: novos endpoints sob `/integracoes/slack` (prefixo já está no proxy); `contract/openapi.json` e tipos gerados mudam.
- **Frontend**: card, página de retorno, rotas, menu de integrações e página de privacidade.
- **Deploy**: variáveis `APP_SLACK_*` (opcionais) e criação manual do app no Slack.
- **Privacidade**: títulos de tarefas e hábitos do plano passam a ser enviados a um serviço externo, só para quem conectar.
- **Dependências**: nenhuma nova.
