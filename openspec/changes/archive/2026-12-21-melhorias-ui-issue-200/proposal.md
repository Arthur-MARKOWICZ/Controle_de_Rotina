## Why

A revisão de UI/UX da issue #200 achou problemas reais em quatro telas (edição de projeto, integração com o GitHub, histórico e plano) e inconsistência entre as páginas de detalhe. O pior é um bug (erro de carga mostra formulário vazio com Salvar habilitado) e uma lacuna de produto: o usuário não sabe como liberar mais repositórios para o app, porque isso só se faz no GitHub e nada o leva até lá. As soluções de UI foram escolhidas em comparativos HTML (`.ui-opcoes/`).

## What Changes

- **GitHub (integrações):** o card em `/perfil/integracoes` vira tabela de repositórios liberados (visibilidade, projeto ligado, "Criar projeto"), com "Liberar mais no GitHub" (link direto à página da instalação) e "Atualizar". Skeleton, `conectadoEm`, botão "Conectar GitHub", aviso de sucesso fechável.
- **GitHub (projeto):** a seção "Repositório do GitHub" mostra o repo ligado numa linha (ícone, `dono/repo`, badge Privado/Público, link externo, menu ⋯ com Trocar/Abrir/Desligar); sem repo, estado vazio que explica o que ligar faz e oferece "Escolher" e "Liberar outro no GitHub". Largura total, ajuda ligada aos switches por `aria-describedby`, feedback ao alternar, combobox com busca, erro do status visível (só oculta quando indisponível no servidor).
- **API:** novo `GET /integracoes/github/gerenciar` devolve a URL da página da instalação no GitHub (conta pessoal ou organização).
- **Edição de projeto:** coluna única com `PageHeader`, "Voltar aos projetos" no topo, dados primeiro, depois GitHub e esperas; Arquivar/Reativar no menu ⋯; estado de erro com "Tentar de novo" sem formulário; skeleton do hub; aviso de alterações não salvas.
- **Páginas de detalhe (projeto, objetivo, hábito):** `PageHeader` único com voltar, badges e cartão de destaque com a métrica-chave de cada entidade.
- **Histórico:** seletor Resumo/Tabela. Resumo: referência de comparação uma vez no cabeçalho e variação em chip; calibração em seção própria. Tabela: uma linha por dia, com total e variação. Erro com "Tentar de novo", período vazio mostra zeros com variação, visão Dia lista blocos concluídos.
- **API:** novo `GET /historico/semana/dias` devolve os 7 resumos diários de uma vez (substitui as 7 chamadas por dia da visão semana).
- **Plano:** resumo compacto no topo (capacidade e avisos como chips) e barra de ação fixa no rodapé; "Nada para aprovar" vira estado vazio com ações; "removidos na nova versão" vira chips dispensáveis; abas e dias com visuais distintos; contagem de Hábitos sem mudar a largura da aba.

Fora do escopo: criar projeto a partir de repositório em um único passo (o botão "Criar projeto" só abre o fluxo de novo projeto com o repo pré-selecionado), vários repositórios por projeto, linha do tempo por horário no plano, navegação de dia no cabeçalho do plano.

## Capabilities

### New Capabilities
- `github-gerenciar-instalacao`: URL para o usuário gerenciar os repositórios liberados da instalação no GitHub.
- `ui-github-repositorios`: tabela de repositórios em Integrações e seção de repositório no projeto.
- `ui-projeto-detalhe`: página de edição do projeto (estados, ordem, ciclo de vida, alterações não salvas).
- `ui-pagina-detalhe`: padrão de cabeçalho das páginas de detalhe de projeto, objetivo e hábito.
- `historico-serie-diaria`: série de 7 resumos diários da semana em uma chamada.
- `ui-historico`: seletor Resumo/Tabela, comparação, calibração e estados.
- `ui-plano-dia`: resumo compacto, barra de aprovação fixa, avisos e estados vazios do plano.

### Modified Capabilities
<!-- Nenhuma: os requisitos existentes de ui-github-sync-automatica e ui-habito-pagina continuam valendo; esta change só reorganiza onde aparecem. -->

## Impact

- **Backend:** `IntegracaoGithubController`/`IntegracaoGithubService` (novo endpoint), `GithubAppClient` (ler `html_url` e tipo da conta), `HistoricoController`/`HistoricoService` (novo endpoint). Sem migração de banco.
- **Contrato:** `contract/openapi.json` e os `schema.d.ts` do front e do MCP regenerados; prefixos `/integracoes/github` e `/historico` já estão no proxy.
- **Frontend:** `integracao/`, `projeto/`, `layout/PageHeader`, `objetivo/`, `habito/`, `historico/`, `pages/HomePage.tsx`, estilos correspondentes. Requer atualizar testes e os limites de cobertura.
- **Mobile/MCP:** só regeneração de tipos do contrato (sem mudança de comportamento).
