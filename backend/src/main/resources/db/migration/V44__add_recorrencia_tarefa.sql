ALTER TABLE tarefa
    ADD COLUMN recorrencia VARCHAR(10),
    ADD COLUMN recorrencia_copiar_subtarefas BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN recorrencia_dia_mes SMALLINT,
    ADD COLUMN recorrencia_anterior_id UUID REFERENCES tarefa (id) ON DELETE SET NULL;

-- No máximo uma sucessora por ocorrência, mesmo que a sucessora seja excluída (soft delete).
CREATE UNIQUE INDEX uq_tarefa_recorrencia_anterior ON tarefa (recorrencia_anterior_id);
