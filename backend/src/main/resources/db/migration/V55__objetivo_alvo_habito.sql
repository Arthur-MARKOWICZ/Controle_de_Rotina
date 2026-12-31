-- Alvo somado de um hábito de métrica (#317): a fonte é a unidade (lançamento à mão) ou o hábito.
ALTER TABLE objetivo
    ADD COLUMN alvo_habito_id UUID,
    ADD CONSTRAINT fk_objetivo_alvo_habito FOREIGN KEY (alvo_habito_id) REFERENCES habito (id)
        DEFERRABLE INITIALLY IMMEDIATE,
    DROP CONSTRAINT ck_objetivo_alvo,
    ADD CONSTRAINT ck_objetivo_alvo CHECK (
        (alvo_valor IS NULL AND alvo_unidade IS NULL AND alvo_habito_id IS NULL)
        OR (alvo_valor IS NOT NULL AND alvo_valor BETWEEN 1 AND 10000000
            AND num_nonnulls(alvo_unidade, alvo_habito_id) = 1)
    );

CREATE INDEX idx_objetivo_alvo_habito ON objetivo (alvo_habito_id) WHERE alvo_habito_id IS NOT NULL;
