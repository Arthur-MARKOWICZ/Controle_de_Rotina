CREATE TABLE janela_horario (
    id          UUID PRIMARY KEY,
    usuario_id  UUID NOT NULL,
    dia_semana  VARCHAR(20) NOT NULL,
    inicio      TIME NOT NULL,
    fim         TIME NOT NULL,
    CONSTRAINT fk_janela_horario_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT ck_janela_horario_ordem CHECK (fim > inicio),
    CONSTRAINT ck_janela_horario_dia CHECK (dia_semana IN (
        'SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA', 'SEXTA', 'SABADO', 'DOMINGO'
    ))
);

CREATE INDEX idx_janela_horario_usuario ON janela_horario (usuario_id);

ALTER TABLE bloco_plano ADD COLUMN hora_inicio TIME;
ALTER TABLE bloco_plano ADD COLUMN fora_janela BOOLEAN NOT NULL DEFAULT false;
