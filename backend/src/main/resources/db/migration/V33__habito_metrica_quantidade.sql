-- Hábito por quantidade (issue #110): tipo, unidade, meta diária; duração passa a ser opcional.
ALTER TABLE habito
    ADD COLUMN tipo         VARCHAR(20) NOT NULL DEFAULT 'TEMPO',
    ADD COLUMN unidade      VARCHAR(30),
    ADD COLUMN meta_diaria  INTEGER;

ALTER TABLE habito
    ALTER COLUMN duracao_minutos DROP NOT NULL;

ALTER TABLE habito
    ADD CONSTRAINT ck_habito_tipo CHECK (tipo IN ('TEMPO', 'METRICA')),
    ADD CONSTRAINT ck_habito_tipo_campos CHECK (
        (tipo = 'TEMPO'
            AND duracao_minutos IS NOT NULL
            AND unidade IS NULL
            AND meta_diaria IS NULL)
        OR
        (tipo = 'METRICA'
            AND duracao_minutos IS NULL
            AND unidade IS NOT NULL
            AND char_length(btrim(unidade)) BETWEEN 1 AND 30
            AND meta_diaria BETWEEN 1 AND 100000)
    );

-- Um registro por (hábito, dia em BRT). meta_dia é cópia da meta vigente no primeiro lançamento do dia;
-- xp guarda o XP vigente do dia (espelha o xp_evento HABITO_METRICA_DIA).
CREATE TABLE habito_metrica_dia (
    id          UUID PRIMARY KEY,
    usuario_id  UUID NOT NULL,
    habito_id   UUID NOT NULL,
    data        DATE NOT NULL,
    valor       INTEGER NOT NULL,
    meta_dia    INTEGER NOT NULL,
    xp          INTEGER NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_habito_metrica_dia_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT fk_habito_metrica_dia_habito FOREIGN KEY (habito_id) REFERENCES habito (id) ON DELETE CASCADE,
    CONSTRAINT uk_habito_metrica_dia_habito_data UNIQUE (habito_id, data),
    CONSTRAINT ck_habito_metrica_dia_valor CHECK (valor >= 0),
    CONSTRAINT ck_habito_metrica_dia_meta CHECK (meta_dia BETWEEN 1 AND 100000),
    CONSTRAINT ck_habito_metrica_dia_xp CHECK (xp >= 0)
);

CREATE INDEX idx_habito_metrica_dia_usuario_data ON habito_metrica_dia (usuario_id, data);

-- Novo tipo de evento de XP: um por (hábito, dia), atualizável e removível.
ALTER TABLE xp_evento DROP CONSTRAINT ck_xp_evento_tipo;
ALTER TABLE xp_evento
    ADD CONSTRAINT ck_xp_evento_tipo CHECK (
        tipo IN ('BLOCO_CONCLUIDO', 'TAREFA_FINALIZADA', 'HABITO_METRICA_DIA')
    );
