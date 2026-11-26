-- Conexão do usuário com uma instalação do GitHub App (issue #104).
-- Um para um nos dois sentidos: cada usuário tem no máximo uma instalação, e cada instalação pertence
-- a no máximo um usuário. Sem soft delete: desconectar apaga a linha. Cascata da conta (convenção V29).
CREATE TABLE github_instalacao (
    id              uuid         PRIMARY KEY,
    usuario_id      uuid         NOT NULL,
    installation_id bigint       NOT NULL,
    conta           varchar(100) NOT NULL,
    created_at      timestamptz  NOT NULL,
    CONSTRAINT fk_github_instalacao_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_github_instalacao_usuario UNIQUE (usuario_id),
    CONSTRAINT uk_github_instalacao_installation UNIQUE (installation_id)
);
