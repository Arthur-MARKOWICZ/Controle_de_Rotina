-- Projeto ligado a no máximo um repositório do GitHub (issue #105, parte da #58).
-- github_repo_id é o id global do repo (não muda ao renomear ou transferir) e é a chave de roteamento
-- dos webhooks; github_repo é o "dono/repo" em minúsculas, no mesmo formato da V30, para exibição.
ALTER TABLE projeto
    ADD COLUMN github_repo_id BIGINT,
    ADD COLUMN github_repo VARCHAR(140);

-- Um repo por projeto do usuário, arquivado ou não. NULL não colide em UNIQUE.
ALTER TABLE projeto
    ADD CONSTRAINT uk_projeto_github_repo UNIQUE (usuario_id, github_repo_id);

ALTER TABLE projeto
    ADD CONSTRAINT ck_projeto_github_completo CHECK (
        (github_repo_id IS NULL AND github_repo IS NULL)
        OR (github_repo_id IS NOT NULL AND github_repo IS NOT NULL)
    );

ALTER TABLE projeto
    ADD CONSTRAINT ck_projeto_github_repo_id CHECK (github_repo_id IS NULL OR github_repo_id > 0);

ALTER TABLE projeto
    ADD CONSTRAINT ck_projeto_github_repo CHECK (github_repo IS NULL OR github_repo ~ '^[a-z0-9._-]+/[a-z0-9._-]+$');
