-- Sem preenchimento: contas anteriores nascem não confirmadas e nada é enviado em massa.
ALTER TABLE usuario
    ADD COLUMN email_verificado_em TIMESTAMPTZ;

CREATE TABLE email_verificacao_token (
    id          UUID PRIMARY KEY,
    usuario_id  UUID NOT NULL,
    email       VARCHAR(255) NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_email_verificacao_token_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_email_verificacao_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_email_verificacao_token_usuario ON email_verificacao_token (usuario_id, created_at DESC);
