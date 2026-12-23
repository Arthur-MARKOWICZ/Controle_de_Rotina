-- Feed iCal (change feed-ical-plano-prazos): um por usuário; só o SHA-256 do token fica no banco.
CREATE TABLE ical_feed (
    usuario_id  uuid        PRIMARY KEY,
    token_hash  varchar(64) NOT NULL,
    inicio_dia  time,
    created_at  timestamptz NOT NULL,
    CONSTRAINT fk_ical_feed_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_ical_feed_token_hash UNIQUE (token_hash)
);
