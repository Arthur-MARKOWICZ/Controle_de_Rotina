package com.controlerotina.marco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** V50: unicidade (com e sem objetivo), CHECK de tipo e exclusão em cascata. */
@Testcontainers
class MarcoMigrationIT {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 27);

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static MarcoCenario cenario;

    private UUID usuario;
    private UUID objetivo;

    @BeforeAll
    static void migrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        cenario = new MarcoCenario(jdbc);
        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @BeforeEach
    void semear() {
        usuario = cenario.usuario();
        objetivo = cenario.objetivo(usuario, "Inglês");
    }

    @Test
    void deveAceitarLimitesObjetivosEUsuariosDiferentes() {
        UUID outroObjetivo = cenario.objetivo(usuario, "Violão");
        UUID outroUsuario = cenario.usuario();

        cenario.marcoSemanas(usuario, 1, DIA);
        cenario.marcoSemanas(usuario, 4, DIA);
        cenario.marcoHoras(usuario, objetivo, 10, DIA);
        cenario.marcoHoras(usuario, outroObjetivo, 10, DIA);
        cenario.marcoSemanas(outroUsuario, 1, DIA);

        assertThat(cenario.marcos(usuario)).hasSize(4);
        assertThat(cenario.marcos(outroUsuario)).hasSize(1);
    }

    @Test
    void deveBarrarMarcoDeSemanasRepetidoMesmoComObjetivoNulo() {
        UUID original = cenario.marcoSemanas(usuario, 4, DIA);

        assertThatThrownBy(() -> cenario.marcoSemanas(usuario, 4, DIA.plusDays(7)))
                .isInstanceOf(DuplicateKeyException.class);
        assertThat(cenario.marcos(usuario)).extracting(MarcoCenario.Gravado::id).containsExactly(original);
    }

    @Test
    void deveBarrarMarcoDeHorasRepetidoNoMesmoObjetivo() {
        UUID original = cenario.marcoHoras(usuario, objetivo, 10, DIA);

        assertThatThrownBy(() -> cenario.marcoHoras(usuario, objetivo, 10, DIA.plusDays(1)))
                .isInstanceOf(DuplicateKeyException.class);
        assertThat(cenario.marcos(usuario)).extracting(MarcoCenario.Gravado::id).containsExactly(original);
    }

    @Test
    void deveBarrarMarcoDeHorasSemObjetivo() {
        assertThatThrownBy(() -> cenario.marcoHoras(usuario, null, 10, DIA))
                .isInstanceOf(DataIntegrityViolationException.class)
                .isNotInstanceOf(DuplicateKeyException.class);
        assertThat(cenario.marcos(usuario)).isEmpty();
    }

    @Test
    void deveBarrarMarcoDeSemanasComObjetivo() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO marco (id, usuario_id, tipo, objetivo_id, limite, alcancado_em, created_at)
                VALUES (?, ?, 'SEMANAS_CUMPRIDAS', ?, 4, ?, now())
                """, UUID.randomUUID(), usuario, objetivo, DIA))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(cenario.marcos(usuario)).isEmpty();
    }

    @Test
    void deveApagarOsMarcosDoUsuarioExcluidoEManterOsDosOutros() {
        UUID outro = cenario.usuario();
        cenario.marcoSemanas(usuario, 1, DIA);
        cenario.marcoHoras(usuario, objetivo, 10, DIA);
        cenario.marcoSemanas(outro, 1, DIA);

        jdbc.update("DELETE FROM usuario WHERE id = ?", usuario);

        assertThat(cenario.marcos(usuario)).isEmpty();
        assertThat(cenario.marcos(outro)).hasSize(1);
    }

    @Test
    void deveApagarSoOsMarcosDoObjetivoExcluido() {
        cenario.marcoSemanas(usuario, 1, DIA);
        cenario.marcoHoras(usuario, objetivo, 10, DIA);

        jdbc.update("DELETE FROM objetivo WHERE id = ?", objetivo);

        assertThat(cenario.marcos(usuario)).extracting(MarcoCenario.Gravado::tipo)
                .containsExactly("SEMANAS_CUMPRIDAS");
    }
}
