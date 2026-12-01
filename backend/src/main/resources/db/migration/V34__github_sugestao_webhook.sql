-- Extensão do vínculo tarefa ↔ issue com id global + tabelas de webhook/sugestão (issue #107).
-- Os quatro campos do vínculo vêm juntos ou ficam nulos. github_issue_id é a chave estável anti-loop.
ALTER TABLE tarefa
    ADD COLUMN github_issue_id BIGINT;

ALTER TABLE tarefa
    DROP CONSTRAINT ck_tarefa_github_completo;

ALTER TABLE tarefa
    ADD CONSTRAINT ck_tarefa_github_completo CHECK (
        (github_repo IS NULL AND github_issue_numero IS NULL AND github_issue_url IS NULL AND github_issue_id IS NULL)
        OR (github_repo IS NOT NULL AND github_issue_numero IS NOT NULL AND github_issue_url IS NOT NULL AND github_issue_id IS NOT NULL)
    );

ALTER TABLE tarefa
    ADD CONSTRAINT ck_tarefa_github_issue_id CHECK (github_issue_id IS NULL OR github_issue_id > 0);

-- NULL não colide em UNIQUE; uma issue liga-se a no máximo uma tarefa por usuário, mesmo apagada.
ALTER TABLE tarefa
    ADD CONSTRAINT uk_tarefa_github_issue_id UNIQUE (usuario_id, github_issue_id);

CREATE TABLE github_webhook_delivery (
    delivery_id VARCHAR(64) PRIMARY KEY,
    recebido_em TIMESTAMPTZ NOT NULL
);

CREATE TABLE github_sugestao (
    id                  UUID PRIMARY KEY,
    usuario_id          UUID NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    projeto_id          UUID NOT NULL REFERENCES projeto (id) ON DELETE CASCADE,
    github_repo         VARCHAR(140) NOT NULL,
    github_issue_numero INTEGER NOT NULL CHECK (github_issue_numero > 0),
    github_issue_id     BIGINT NOT NULL CHECK (github_issue_id > 0),
    titulo              VARCHAR(120) NOT NULL,
    corpo               VARCHAR(2000) NOT NULL,
    url                 VARCHAR(500) NOT NULL,
    status              VARCHAR(20) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_github_sugestao_issue UNIQUE (usuario_id, github_issue_id)
);

CREATE INDEX idx_github_sugestao_usuario_status
    ON github_sugestao (usuario_id, status);

CREATE INDEX idx_github_sugestao_usuario_projeto_status
    ON github_sugestao (usuario_id, projeto_id, status);
