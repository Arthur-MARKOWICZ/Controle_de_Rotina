-- Importação de uma base do Notion (change notion-importar). Uma conexão por usuário (cascata da conta, V29).
CREATE TABLE notion_conexao (
    id            uuid        PRIMARY KEY,
    usuario_id    uuid        NOT NULL,
    token_cifrado text        NOT NULL,
    created_at    timestamptz NOT NULL,
    CONSTRAINT fk_notion_conexao_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT uk_notion_conexao_usuario UNIQUE (usuario_id)
);

-- Página de origem: impede importar duas vezes, inclusive depois de apagada a tarefa (soft delete).
ALTER TABLE tarefa ADD COLUMN notion_page_id varchar(64);
ALTER TABLE tarefa ADD CONSTRAINT uk_tarefa_usuario_notion_page UNIQUE (usuario_id, notion_page_id);
