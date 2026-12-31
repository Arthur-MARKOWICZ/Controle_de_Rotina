# ui-verificacao-email Specification

## Purpose

Define a página web de confirmação de e-mail e o aviso não bloqueante mostrado a quem ainda não confirmou.

## Requirements

### Requirement: Página de confirmação
A página pública `/confirmar-email` MUST ler o token do fragmento, removê-lo da barra de endereço e confirmar somente após o usuário acionar "Confirmar e-mail", com o botão desabilitado durante o envio.

#### Scenario: Confirmação
- **GIVEN** a página aberta com um token válido
- **WHEN** o usuário aciona "Confirmar e-mail"
- **THEN** vê que o e-mail foi confirmado e um link para continuar

#### Scenario: Só abrir o link
- **WHEN** a página carrega
- **THEN** nenhuma requisição de confirmação é feita

#### Scenario: Link sem token, expirado ou usado
- **WHEN** não há token ou a API responde `400`
- **THEN** vê o aviso de link inválido e a orientação de entrar na conta para pedir outro

#### Scenario: Falha temporária
- **WHEN** ocorre erro de rede, `429`, `500` ou resposta que não é JSON válido
- **THEN** vê o erro e pode tentar de novo com o mesmo token

### Requirement: Aviso de e-mail não confirmado
Nas telas autenticadas, enquanto o e-mail não estiver confirmado, o web MUST mostrar um aviso não bloqueante com o endereço, "Reenviar" e "Corrigir e-mail" (leva a `/perfil/conta`). O usuário MUST poder dispensá-lo até o fim da sessão do navegador.

#### Scenario: Conta não confirmada
- **WHEN** o usuário entra
- **THEN** vê o aviso e continua podendo usar a tela

#### Scenario: Conta confirmada ou estado desconhecido
- **WHEN** o e-mail está confirmado, ou a consulta da conta falha
- **THEN** nenhum aviso aparece

#### Scenario: Reenvio
- **WHEN** aciona "Reenviar"
- **THEN** o botão fica indisponível até a resposta e a tela confirma o envio

#### Scenario: Reenvio limitado ou com falha
- **WHEN** a API responde `429` ou o pedido falha
- **THEN** o aviso mostra a mensagem correspondente e permite tentar depois

#### Scenario: Atualização do estado
- **WHEN** o usuário confirma em outra aba e volta, ou troca o e-mail no perfil
- **THEN** o aviso some ou aparece sem recarregar a página

#### Scenario: Dispensado
- **WHEN** o usuário dispensa o aviso
- **THEN** ele não reaparece na mesma sessão para o mesmo endereço
