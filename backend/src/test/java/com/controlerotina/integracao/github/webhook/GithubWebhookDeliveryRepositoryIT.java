package com.controlerotina.integracao.github.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.github.repository.GithubWebhookDeliveryRepository;

@SpringBootTest
@Testcontainers
class GithubWebhookDeliveryRepositoryIT {

    private static final Instant AGORA = Instant.parse("2026-12-01T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    GithubWebhookDeliveryRepository repository;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void deveRegistrarDeliveryNovoUmaVez() {
        String id = "delivery-" + UUID.randomUUID();

        Integer primeira = tx.execute(s -> repository.registrarSeNovo(id, AGORA));
        Integer segunda = tx.execute(s -> repository.registrarSeNovo(id, AGORA.plusSeconds(60)));

        assertThat(primeira).isEqualTo(1);
        assertThat(segunda).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_webhook_delivery WHERE delivery_id = ?", Long.class, id))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject(
                "SELECT recebido_em FROM github_webhook_delivery WHERE delivery_id = ?",
                Instant.class, id)).isEqualTo(AGORA);
    }
}
