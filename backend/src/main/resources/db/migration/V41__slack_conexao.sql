-- Resumo do dia no Slack (change slack-resumo-do-dia). Uma conexão por usuário (cascata da conta, convenção V29).
-- canal/canal_id nulos = mensagem direta. ultimo_envio garante no máximo uma mensagem por dia.
CREATE TABLE slack_conexao (
    id                uuid        PRIMARY KEY,
    usuario_id        uuid        NOT NULL,
    team_id           text        NOT NULL,
    slack_user_id     text        NOT NULL,
    bot_token_cifrado text        NOT NULL,
    canal             text,
    canal_id          text,
    situacao          varchar(20) NOT NULL,
    erro_envio        text,
    ultimo_envio      date,
    created_at        timestamptz NOT NULL,
    CONSTRAINT fk_slack_conexao_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_slack_conexao_usuario UNIQUE (usuario_id),
    CONSTRAINT ck_slack_conexao_situacao CHECK (situacao IN ('ATIVA', 'REVOGADA'))
);
