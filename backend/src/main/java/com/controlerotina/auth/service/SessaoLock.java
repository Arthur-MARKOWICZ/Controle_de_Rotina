package com.controlerotina.auth.service;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Serializa rotação e revogação da mesma sessão na transação corrente. */
@Component
public class SessaoLock {

    private final JdbcTemplate jdbcTemplate;

    public SessaoLock(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void lock(UUID sessaoId) {
        if (sessaoId == null) {
            return;
        }
        long chave = sessaoId.getMostSignificantBits() ^ sessaoId.getLeastSignificantBits();
        jdbcTemplate.query(
                "select pg_advisory_xact_lock(?)",
                ps -> ps.setLong(1, chave),
                rs -> null);
    }
}
