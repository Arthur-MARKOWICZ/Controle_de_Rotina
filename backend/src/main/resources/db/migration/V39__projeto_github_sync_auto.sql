-- Sincronização automática GitHub <-> tarefas por projeto (issue #194). Opt-in, desligada por padrão.
-- Só faz sentido com repo ligado; a CHECK garante o reset no banco (ver desligarRepoGithub e os UPDATEs em massa).
ALTER TABLE projeto
    ADD COLUMN github_criar_tarefa_auto BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN github_criar_issue_auto BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE projeto
    ADD CONSTRAINT ck_projeto_github_sync_auto CHECK (
        github_repo_id IS NOT NULL OR (NOT github_criar_tarefa_auto AND NOT github_criar_issue_auto)
    );

-- Código da última falha da criação automática de issue (PERMISSAO_AUSENTE, GITHUB_INDISPONIVEL, PROJETO_SEM_REPO).
ALTER TABLE tarefa
    ADD COLUMN github_issue_auto_erro VARCHAR(30);
