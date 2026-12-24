# ui-aviso-bloco Specification

## Purpose
Avisa o usuário, por notificação do navegador e só se ele quiser, que um bloco do plano de hoje chegou ao horário.

## Requirements

### Requirement: Aviso é opcional e por aparelho
O aviso SHALL vir desligado. A permissão de notificação MUST ser pedida só quando o usuário liga o aviso em Perfil > Conta, e a escolha vale para aquele navegador.

#### Scenario: Permissão concedida
- **WHEN** o usuário liga o aviso e concede a permissão
- **THEN** o aviso fica ligado e continua assim depois de recarregar

#### Scenario: Permissão negada
- **WHEN** o usuário liga o aviso e a permissão é negada ou já estava bloqueada
- **THEN** o aviso continua desligado e a tela explica como liberar no navegador

#### Scenario: Navegador sem notificação
- **WHEN** o navegador não oferece notificações (iPhone fora da tela de início)
- **THEN** o controle aparece desabilitado, com a orientação de instalar o app

### Requirement: Aviso dispara no início do bloco
Com o aviso ligado, a permissão concedida e o app aberto e logado, o sistema SHALL notificar quando um bloco `NAO_INICIADO` do plano aprovado de hoje (BRT) com horário chega ao início, com horário, título e duração.

#### Scenario: Bloco chega ao horário
- **WHEN** são 14:00 em São Paulo e há um bloco não iniciado às 14:00
- **THEN** sai uma notificação em até um minuto, com "14:00", o título e a duração

#### Scenario: Atraso além da tolerância
- **WHEN** o app é aberto 5 minutos ou mais depois do início do bloco
- **THEN** nada é notificado para esse bloco

#### Scenario: Não repetir
- **WHEN** o bloco já foi avisado neste navegador, mesmo após recarregar ou com duas abas
- **THEN** o usuário não recebe um segundo aviso dele

#### Scenario: Nada a avisar
- **WHEN** o plano é rascunho ou inexistente, ou o bloco não tem horário, ou já foi iniciado, concluído ou abortado, ou a tarefa do bloco está finalizada ou cancelada
- **THEN** nada é notificado

#### Scenario: Falha na consulta
- **WHEN** a consulta falha por rede, erro do servidor ou sessão expirada
- **THEN** nada é notificado, nenhum erro aparece na tela e a próxima checagem tenta de novo

#### Scenario: Aviso desligado
- **WHEN** o aviso está desligado
- **THEN** o app não faz consultas para isso

### Requirement: Toque e saída da conta
Tocar na notificação SHALL trazer o app para a frente. Ao sair da conta, o sistema MUST parar de avisar e fechar as notificações visíveis.

#### Scenario: Tocar na notificação
- **WHEN** o usuário toca no aviso
- **THEN** a janela do app ganha foco, ou abre no plano do dia se não houver nenhuma

#### Scenario: Logout
- **WHEN** o usuário sai da conta
- **THEN** as notificações visíveis são fechadas e nenhuma nova sai
