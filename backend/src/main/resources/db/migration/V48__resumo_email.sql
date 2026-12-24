ALTER TABLE usuario
    ADD COLUMN resumo_email boolean NOT NULL DEFAULT false,
    ADD COLUMN resumo_email_enviado_em date;
