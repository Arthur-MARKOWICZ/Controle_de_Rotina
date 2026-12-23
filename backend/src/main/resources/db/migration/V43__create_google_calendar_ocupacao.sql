-- Desconto de compromissos do Google (change google-ocupacao-capacidade). Só minutos por dia, sem conteúdo de evento.
ALTER TABLE google_calendar_conexao
    ADD COLUMN permissao_agenda boolean NOT NULL DEFAULT false,
    ADD COLUMN ocupacao_inicio  time,
    ADD COLUMN ocupacao_fim     time;

CREATE TABLE google_calendar_ocupacao (
    conexao_id uuid    NOT NULL,
    data_dia   date    NOT NULL,
    minutos    integer NOT NULL,
    PRIMARY KEY (conexao_id, data_dia),
    CONSTRAINT fk_google_calendar_ocupacao_conexao FOREIGN KEY (conexao_id)
        REFERENCES google_calendar_conexao (id) ON DELETE CASCADE
);
