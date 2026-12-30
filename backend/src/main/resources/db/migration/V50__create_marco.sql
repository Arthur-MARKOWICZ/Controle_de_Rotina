-- Marcos de constância (issue #242): semanas cumpridas e horas por objetivo, concedidos uma única vez.
-- NULLS NOT DISTINCT: sem ele, os marcos de semanas (objetivo nulo) poderiam se repetir.

CREATE TABLE marco (
    id            UUID PRIMARY KEY,
    usuario_id    UUID NOT NULL,
    tipo          VARCHAR(30) NOT NULL,
    objetivo_id   UUID,
    limite        INTEGER NOT NULL,
    alcancado_em  DATE NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_marco_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT fk_marco_objetivo FOREIGN KEY (objetivo_id) REFERENCES objetivo (id) ON DELETE CASCADE,
    CONSTRAINT uk_marco UNIQUE NULLS NOT DISTINCT (usuario_id, tipo, objetivo_id, limite),
    CONSTRAINT ck_marco_tipo CHECK (
        (tipo = 'SEMANAS_CUMPRIDAS' AND objetivo_id IS NULL)
        OR (tipo = 'HORAS_OBJETIVO' AND objetivo_id IS NOT NULL)
    )
);
