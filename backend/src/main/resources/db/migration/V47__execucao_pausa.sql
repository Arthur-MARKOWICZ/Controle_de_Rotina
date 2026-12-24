-- Pausas Pomodoro da execução (issue #241). O tempo pausado não conta como executado.
-- ON DELETE CASCADE em execucao_id: ITs e limpezas que apagam `execucao` continuam válidos.
-- ON DELETE CASCADE em usuario_id: exclusão de conta (V29).

CREATE TABLE execucao_pausa (
    id            UUID PRIMARY KEY,
    execucao_id   UUID NOT NULL,
    usuario_id    UUID NOT NULL,
    iniciado_em   TIMESTAMPTZ NOT NULL,
    encerrado_em  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_execucao_pausa_execucao FOREIGN KEY (execucao_id) REFERENCES execucao (id) ON DELETE CASCADE,
    CONSTRAINT fk_execucao_pausa_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT ck_execucao_pausa_intervalo CHECK (encerrado_em IS NULL OR encerrado_em >= iniciado_em)
);

CREATE INDEX idx_execucao_pausa_execucao ON execucao_pausa (execucao_id);
CREATE INDEX idx_execucao_pausa_usuario ON execucao_pausa (usuario_id);
CREATE UNIQUE INDEX uk_execucao_pausa_aberta ON execucao_pausa (execucao_id) WHERE encerrado_em IS NULL;
