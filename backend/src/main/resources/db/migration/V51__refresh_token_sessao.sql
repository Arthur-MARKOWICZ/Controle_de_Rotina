-- Sessões ativas (issue #237): identidade estável, início, dispositivo e motivo da revogação.
-- Colunas anuláveis para a versão anterior em rollback continuar inserindo sem elas.
ALTER TABLE refresh_token ADD COLUMN sessao_id UUID;
ALTER TABLE refresh_token ADD COLUMN sessao_iniciada_em TIMESTAMPTZ;
ALTER TABLE refresh_token ADD COLUMN dispositivo VARCHAR(80);
ALTER TABLE refresh_token ADD COLUMN motivo_revogacao VARCHAR(16);

-- Tokens ativos ganham sessão própria; agentes MCP reutilizam o agente_id já estável na rotação.
UPDATE refresh_token
SET sessao_id = CASE
        WHEN origem = 'MCP' AND agente_id IS NOT NULL THEN agente_id
        ELSE gen_random_uuid()
    END,
    sessao_iniciada_em = created_at
WHERE revoked_at IS NULL
  AND sessao_id IS NULL;

CREATE INDEX idx_refresh_token_sessao_ativa
    ON refresh_token (usuario_id, sessao_id)
    WHERE revoked_at IS NULL AND sessao_id IS NOT NULL;
