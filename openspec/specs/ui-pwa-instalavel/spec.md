# ui-pwa-instalavel Specification

## Purpose
Permite instalar o app web no computador e no celular, com ícone próprio, sem que a instalação prenda uma versão antiga.

## Requirements

### Requirement: App é instalável
O app web SHALL oferecer manifest com nome, ícones de 192 e 512 pixels (incluindo um maskable), URL inicial e exibição standalone, além de ícone para a tela inicial do iOS.

#### Scenario: Instalar no Chrome
- **WHEN** o usuário abre o app servido em HTTPS no Chrome
- **THEN** o navegador oferece instalar, e o app instalado abre em janela própria com o ícone do produto

#### Scenario: Adicionar à tela inicial no iPhone
- **WHEN** o usuário usa "Adicionar à Tela de Início" no Safari
- **THEN** o atalho tem o ícone do produto e abre sem a barra do navegador

### Requirement: Deploy novo não fica preso em cache
A instalação SHALL NOT guardar respostas em cache no aparelho. O manifest e o service worker MUST ser servidos com revalidação obrigatória.

#### Scenario: Recarregar depois de um deploy
- **WHEN** uma versão nova é publicada e o usuário recarrega o app instalado
- **THEN** a versão nova é carregada sem limpar cache nem reinstalar

#### Scenario: Service worker atualizado
- **WHEN** o service worker publicado muda
- **THEN** o novo assume sem esperar todas as janelas fecharem

#### Scenario: Sem conexão
- **WHEN** o usuário abre o app sem rede
- **THEN** o navegador mostra o erro normal de conexão, sem tela antiga guardada
