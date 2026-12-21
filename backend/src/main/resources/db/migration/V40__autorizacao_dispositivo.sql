-- Login do MCP por código de dispositivo (change mcp-autorizacao-por-codigo): só hashes dos códigos ficam no banco.
CREATE TABLE autorizacao_dispositivo (
    id                 UUID PRIMARY KEY,
    device_code_hash   VARCHAR(64) NOT NULL,
    user_code_hash     VARCHAR(64) NOT NULL,
    rotulo             VARCHAR(60) NOT NULL,
    status             VARCHAR(16) NOT NULL,
    usuario_id         UUID,
    expires_at         TIMESTAMPTZ NOT NULL,
    ultima_consulta_em TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_autorizacao_dispositivo_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_autorizacao_dispositivo_device UNIQUE (device_code_hash),
    CONSTRAINT uk_autorizacao_dispositivo_user UNIQUE (user_code_hash)
);

CREATE INDEX idx_autorizacao_dispositivo_expires ON autorizacao_dispositivo (expires_at);

ALTER TABLE refresh_token ADD COLUMN origem VARCHAR(8) NOT NULL DEFAULT 'WEB';
ALTER TABLE refresh_token ADD COLUMN rotulo VARCHAR(60);
ALTER TABLE refresh_token ADD COLUMN agente_id UUID;
ALTER TABLE refresh_token ADD COLUMN ultimo_uso_em TIMESTAMPTZ;

CREATE INDEX idx_refresh_token_agente ON refresh_token (usuario_id, agente_id) WHERE agente_id IS NOT NULL;
