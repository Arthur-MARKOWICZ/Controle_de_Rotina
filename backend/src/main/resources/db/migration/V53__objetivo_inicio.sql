-- Início opcional da meta (#315). Metas existentes ficam sem início.
ALTER TABLE objetivo
    ADD COLUMN inicio DATE,
    ADD CONSTRAINT ck_objetivo_periodo CHECK (inicio IS NULL OR prazo IS NULL OR inicio <= prazo);
