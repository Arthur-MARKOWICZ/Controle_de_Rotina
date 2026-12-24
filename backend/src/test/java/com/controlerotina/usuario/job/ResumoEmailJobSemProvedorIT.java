package com.controlerotina.usuario.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.email.EnviadorEmail;

@SpringBootTest(properties = "app.mail.resend-api-key=")
@Testcontainers
class ResumoEmailJobSemProvedorIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @MockitoBean EnviadorEmail enviador;

    @Autowired JdbcTemplate jdbc;
    @Autowired ResumoEmailJob job;

    @Test
    void semProvedorNaoDeveEnviarNemMarcar() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, resumo_email, created_at, updated_at)
                VALUES (?, ?, 'hash', 'Seed', true, now(), now())
                """, id, id + "@email.com");
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos,
                                    created_at, updated_at)
                VALUES (?, ?, 'Imposto', '', 'MEDIA', now() - interval '1 day', 'ATRASADA', 30, now(), now())
                """, UUID.randomUUID(), id);

        job.enviarResumos();

        verifyNoInteractions(enviador);
        assertThat(jdbc.queryForObject("SELECT resumo_email_enviado_em::text FROM usuario WHERE id = ?",
                String.class, id)).isNull();
    }
}
