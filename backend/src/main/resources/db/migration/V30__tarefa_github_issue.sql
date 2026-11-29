-- Vínculo opcional entre tarefa e issue do GitHub (issue #103, parte da #58).
-- Os três campos vêm juntos ou ficam nulos. O repo é gravado em minúsculas.
ALTER TABLE tarefa
    ADD COLUMN github_repo VARCHAR(140),
    ADD COLUMN github_issue_numero INTEGER,
    ADD COLUMN github_issue_url VARCHAR(500);

-- Anti-loop: uma issue liga-se a no máximo uma tarefa por usuário, mesmo que a tarefa esteja apagada.
-- NULL não colide em UNIQUE, então tarefas sem vínculo não são afetadas.
ALTER TABLE tarefa
    ADD CONSTRAINT uk_tarefa_github_issue UNIQUE (usuario_id, github_repo, github_issue_numero);

ALTER TABLE tarefa
    ADD CONSTRAINT ck_tarefa_github_completo CHECK (
        (github_repo IS NULL AND github_issue_numero IS NULL AND github_issue_url IS NULL)
        OR (github_repo IS NOT NULL AND github_issue_numero IS NOT NULL AND github_issue_url IS NOT NULL)
    );

ALTER TABLE tarefa
    ADD CONSTRAINT ck_tarefa_github_numero CHECK (github_issue_numero IS NULL OR github_issue_numero > 0);

ALTER TABLE tarefa
    ADD CONSTRAINT ck_tarefa_github_repo CHECK (github_repo IS NULL OR github_repo ~ '^[a-z0-9._-]+/[a-z0-9._-]+$');
