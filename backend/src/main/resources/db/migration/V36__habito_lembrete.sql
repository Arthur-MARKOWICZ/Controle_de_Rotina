CREATE TABLE habito_lembrete (
    habito_id      UUID NOT NULL,
    minutos_antes  INTEGER NOT NULL,
    CONSTRAINT fk_habito_lembrete_habito FOREIGN KEY (habito_id) REFERENCES habito (id) ON DELETE CASCADE,
    CONSTRAINT pk_habito_lembrete PRIMARY KEY (habito_id, minutos_antes),
    CONSTRAINT ck_habito_lembrete_minutos CHECK (minutos_antes IN (0, 5, 10))
);
