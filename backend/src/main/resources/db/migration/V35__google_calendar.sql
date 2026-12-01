-- Espelho das tarefas com prazo no Google Calendar (change google-calendar-sync).
-- Uma conexão por usuário (cascata da conta, convenção V29). `sincronizando_ate` é a lease da
-- sincronização: nulo ou no passado significa que nenhuma rodada está ativa.
CREATE TABLE google_calendar_conexao (
    id                    uuid         PRIMARY KEY,
    usuario_id            uuid         NOT NULL,
    calendar_id           varchar(255) NOT NULL,
    refresh_token_cifrado text         NOT NULL,
    situacao              varchar(20)  NOT NULL,
    sincronizando_ate     timestamptz,
    created_at            timestamptz  NOT NULL,
    CONSTRAINT fk_google_calendar_conexao_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_google_calendar_conexao_usuario UNIQUE (usuario_id),
    CONSTRAINT ck_google_calendar_conexao_situacao CHECK (situacao IN ('ATIVA', 'REVOGADA'))
);

-- Último estado enviado ao Google por tarefa: a PK garante um evento por tarefa.
CREATE TABLE google_calendar_evento (
    tarefa_id       uuid         PRIMARY KEY,
    conexao_id      uuid         NOT NULL,
    data_dia        date         NOT NULL,
    titulo          varchar(255) NOT NULL,
    sincronizado_em timestamptz  NOT NULL,
    CONSTRAINT fk_google_calendar_evento_tarefa FOREIGN KEY (tarefa_id) REFERENCES tarefa (id) ON DELETE CASCADE,
    CONSTRAINT fk_google_calendar_evento_conexao FOREIGN KEY (conexao_id) REFERENCES google_calendar_conexao (id) ON DELETE CASCADE
);

CREATE INDEX idx_google_calendar_evento_conexao ON google_calendar_evento (conexao_id);
