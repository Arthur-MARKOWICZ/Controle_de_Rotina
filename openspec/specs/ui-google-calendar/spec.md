# ui-google-calendar Specification

## Purpose
Card do Google Calendar na página de integrações do web: conectar, ver o estado, reconectar e desconectar, mais a página que recebe o retorno do consentimento do Google.

## Requirements

### Requirement: Card do Google Calendar mostra o status
A página `/perfil/integracoes` MUST ter um card "Google Calendar". O card MUST mostrar o carregamento enquanto busca o status e, depois, conforme o status: "Conectar" (sem conexão), a conexão ativa com o botão "Desconectar", a conexão revogada com "Reconectar" e "Desconectar", ou um aviso de indisponível sem botões. O card MUST dizer que o **título** das tarefas com prazo será enviado ao Google.

#### Scenario: Usuário conectado
- **GIVEN** o status `conectado: true` e `situacao: "ATIVA"`
- **WHEN** a página carrega
- **THEN** o card mostra "Conectado" e o botão "Desconectar"

#### Scenario: Conexão revogada
- **GIVEN** o status `situacao: "REVOGADA"`
- **WHEN** a página carrega
- **THEN** o card avisa que o acesso foi revogado e mostra "Reconectar" e "Desconectar"

#### Scenario: Integração indisponível
- **GIVEN** o status `disponivel: false`
- **WHEN** a página carrega
- **THEN** o card mostra que a integração não está disponível e não mostra "Conectar"

#### Scenario: Falha ao carregar o status
- **GIVEN** que `GET /integracoes/google` responde 500 ou devolve HTML do proxy
- **WHEN** a página carrega
- **THEN** o card mostra uma mensagem de erro com a opção de tentar de novo e nenhum botão de conectar ou desconectar, sem afetar o card do GitHub

#### Scenario: Aviso de privacidade
- **GIVEN** o card sem conexão
- **WHEN** a página carrega
- **THEN** o texto informa que o título das tarefas com prazo vai para um calendário "Controle de Rotina" no Google

### Requirement: Conectar leva ao consentimento do Google
"Conectar" e "Reconectar" MUST pedir a URL à API e levar o navegador até ela. Enquanto espera a resposta, o botão MUST ficar desabilitado.

#### Scenario: Conectar
- **GIVEN** o usuário sem conexão
- **WHEN** ele clica em "Conectar"
- **THEN** o navegador vai para a `url` devolvida por `GET /integracoes/google/instalar`

#### Scenario: Clique duplo
- **WHEN** o usuário clica duas vezes seguidas em "Conectar"
- **THEN** só um `GET /integracoes/google/instalar` é feito

#### Scenario: Erro ao pedir a URL
- **GIVEN** que `GET /integracoes/google/instalar` responde 503
- **WHEN** o usuário clica em "Conectar"
- **THEN** o card mostra a mensagem do erro e continua na página

### Requirement: Retorno do consentimento conclui a conexão
A rota `/perfil/integracoes/google/retorno` MUST enviar `code` e `state` da URL para `POST /integracoes/google/conexoes`. Em sucesso, MUST ir para `/perfil/integracoes` com aviso de conectado. Se o Google voltar com `error` (por exemplo `access_denied`), MUST NOT chamar a API e MUST mostrar que o usuário não autorizou, com link para voltar. Em erro da API, MUST mostrar uma mensagem conforme o status e um link para voltar.

#### Scenario: Retorno com sucesso
- **GIVEN** a URL `/perfil/integracoes/google/retorno?code=abc&state=xyz`
- **WHEN** a página carrega
- **THEN** `POST /integracoes/google/conexoes` é chamado com `code` e `state`, e o usuário vai para `/perfil/integracoes` com aviso de conectado

#### Scenario: Usuário negou o acesso
- **GIVEN** a URL `/perfil/integracoes/google/retorno?error=access_denied`
- **WHEN** a página carrega
- **THEN** a API não é chamada e a página diz que a autorização foi negada, com link para as integrações

#### Scenario: Parâmetros ausentes
- **GIVEN** a URL de retorno sem `code`
- **WHEN** a página carrega
- **THEN** a API não é chamada e a página mostra erro de retorno inválido

#### Scenario: State inválido
- **GIVEN** que `POST /integracoes/google/conexoes` responde 400 "State inválido"
- **WHEN** a página processa o retorno
- **THEN** a página mostra a mensagem do erro e o link para voltar

#### Scenario: Já conectado
- **GIVEN** que a API responde 409
- **WHEN** a página processa o retorno
- **THEN** a página mostra que já existe conexão e o link para voltar

#### Scenario: Retorno processado duas vezes
- **WHEN** a página de retorno é montada duas vezes (modo estrito do React)
- **THEN** só um `POST /integracoes/google/conexoes` é feito

### Requirement: Desconectar com confirmação
"Desconectar" MUST pedir confirmação dizendo que o calendário "Controle de Rotina" será apagado no Google. Só depois de confirmar MUST chamar `DELETE /integracoes/google`. Em erro, MUST mostrar a mensagem e manter o estado conectado.

#### Scenario: Desconectar confirmado
- **GIVEN** o usuário conectado
- **WHEN** ele clica em "Desconectar" e confirma
- **THEN** `DELETE /integracoes/google` é chamado e o card volta ao estado sem conexão

#### Scenario: Desconectar cancelado
- **WHEN** o usuário clica em "Desconectar" e cancela
- **THEN** nenhuma chamada é feita e o card continua conectado

#### Scenario: Erro ao desconectar
- **GIVEN** que `DELETE /integracoes/google` responde 502
- **WHEN** o usuário confirma
- **THEN** o card mostra "Google indisponível" e continua conectado
