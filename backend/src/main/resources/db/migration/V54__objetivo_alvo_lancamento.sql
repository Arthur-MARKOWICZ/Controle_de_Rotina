-- Alvo manual da meta e lançamentos de avanço (#316).
ALTER TABLE objetivo
    ADD COLUMN alvo_valor INTEGER,
    ADD COLUMN alvo_unidade VARCHAR(30),
    ADD CONSTRAINT ck_objetivo_alvo CHECK (
        (alvo_valor IS NULL AND alvo_unidade IS NULL)
        OR (alvo_valor IS NOT NULL AND alvo_unidade IS NOT NULL AND alvo_valor BETWEEN 1 AND 10000000)
    );

CREATE TABLE objetivo_lancamento (
    id          UUID        NOT NULL,
    usuario_id  UUID        NOT NULL,
    objetivo_id UUID        NOT NULL,
    data        DATE        NOT NULL,
    valor       INTEGER     NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT objetivo_lancamento_pkey PRIMARY KEY (id),
    CONSTRAINT ck_objetivo_lancamento_valor CHECK (valor BETWEEN 1 AND 10000000),
    CONSTRAINT fk_objetivo_lancamento_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT fk_objetivo_lancamento_objetivo FOREIGN KEY (objetivo_id) REFERENCES objetivo (id) ON DELETE CASCADE
);

CREATE INDEX idx_objetivo_lancamento_objetivo ON objetivo_lancamento (objetivo_id, data DESC, created_at DESC);
CREATE INDEX idx_objetivo_lancamento_usuario ON objetivo_lancamento (usuario_id);
