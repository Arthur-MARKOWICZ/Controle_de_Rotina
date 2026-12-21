## MODIFIED Requirements

### Requirement: Imagens versionadas por commit
O deploy SHALL construir as imagens de backend e frontend no CI, publicá-las no GHCR identificadas pelo SHA curto (12 caracteres) do commit e fazer a VPS executar essas imagens, baixadas do GHCR, sem rebuild na VPS.

#### Scenario: Deploy de um commit
- **WHEN** o deploy do commit `abc123def456…` conclui
- **THEN** a VPS tem `controle-rotina-backend:abc123def456` e `controle-rotina-frontend:abc123def456`, e os containers em execução usam essas imagens

#### Scenario: Compose sem versão informada
- **WHEN** o `compose.yaml` é validado ou usado sem `APP_VERSION`
- **THEN** as imagens resolvem para a tag `latest`, sem erro
