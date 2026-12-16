-- Recuperação de senha (change auth-recuperacao-senha): só o SHA-256 do token fica no banco.
-- FK com ON DELETE CASCADE, como toda tabela com usuario_id (V29).
CREATE TABLE senha_redefinicao_token (
    id          UUID PRIMARY KEY,
    usuario_id  UUID NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_senha_redefinicao_token_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_senha_redefinicao_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_senha_redefinicao_token_usuario ON senha_redefinicao_token (usuario_id, created_at DESC);
