package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.ResultSetExtractor;

@ExtendWith(MockitoExtension.class)
class SessaoLockTest {

    private static final UUID SESSAO = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID OUTRA = UUID.fromString("cccccccc-cccc-cccc-dddd-dddddddddddd");

    @Mock
    JdbcTemplate jdbcTemplate;

    @InjectMocks
    SessaoLock lock;

    @Test
    void devePedirAdvisoryLockDaSessao() throws Exception {
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenAnswer(inv -> {
                    PreparedStatement ps = org.mockito.Mockito.mock(PreparedStatement.class);
                    inv.getArgument(1, PreparedStatementSetter.class).setValues(ps);
                    ArgumentCaptor<Long> chave = ArgumentCaptor.forClass(Long.class);
                    verify(ps).setLong(org.mockito.ArgumentMatchers.eq(1), chave.capture());
                    assertThat(chave.getValue())
                            .isEqualTo(SESSAO.getMostSignificantBits() ^ SESSAO.getLeastSignificantBits());
                    return inv.getArgument(2, ResultSetExtractor.class).extractData(org.mockito.Mockito.mock(ResultSet.class));
                });

        lock.lock(SESSAO);

        verify(jdbcTemplate).query(
                org.mockito.ArgumentMatchers.eq("select pg_advisory_xact_lock(?)"),
                any(PreparedStatementSetter.class),
                any(ResultSetExtractor.class));
    }

    @Test
    void sessaoNulaNaoDeveConsultarOBanco() {
        lock.lock(null);

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void mesmaSessaoDeveRepetirAMesmaChave() throws Exception {
        java.util.List<Long> chaves = new java.util.ArrayList<>();
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenAnswer(inv -> {
                    PreparedStatement ps = org.mockito.Mockito.mock(PreparedStatement.class);
                    inv.getArgument(1, PreparedStatementSetter.class).setValues(ps);
                    ArgumentCaptor<Long> chave = ArgumentCaptor.forClass(Long.class);
                    verify(ps).setLong(org.mockito.ArgumentMatchers.eq(1), chave.capture());
                    chaves.add(chave.getValue());
                    return null;
                });

        lock.lock(SESSAO);
        lock.lock(SESSAO);

        assertThat(chaves).hasSize(2);
        assertThat(chaves.get(0)).isEqualTo(chaves.get(1));
        verify(jdbcTemplate, times(2)).query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class));
    }

    @Test
    void sessoesDiferentesDevemGerarChavesIndependentes() throws Exception {
        java.util.List<Long> chaves = new java.util.ArrayList<>();
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenAnswer(inv -> {
                    PreparedStatement ps = org.mockito.Mockito.mock(PreparedStatement.class);
                    inv.getArgument(1, PreparedStatementSetter.class).setValues(ps);
                    ArgumentCaptor<Long> chave = ArgumentCaptor.forClass(Long.class);
                    verify(ps).setLong(org.mockito.ArgumentMatchers.eq(1), chave.capture());
                    chaves.add(chave.getValue());
                    return null;
                });

        lock.lock(SESSAO);
        lock.lock(OUTRA);

        assertThat(chaves.get(0)).isNotEqualTo(chaves.get(1));
    }

    @Test
    void falhaDoBancoDevePropagarSemEngolir() {
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenThrow(new DataAccessResourceFailureException("banco indisponível"));

        assertThatThrownBy(() -> lock.lock(SESSAO))
                .isInstanceOf(DataAccessResourceFailureException.class)
                .hasMessageContaining("banco indisponível");
    }

    @Test
    void lockNuloDepoisDeLockValidoNaoDeveConsultarDeNovo() {
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenReturn(null);

        lock.lock(SESSAO);
        lock.lock(null);

        verify(jdbcTemplate, times(1)).query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class));
    }

    @Test
    void extratorNaoDeveLerLinhaDoAdvisoryLock() throws Exception {
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenAnswer(inv -> inv.getArgument(2, ResultSetExtractor.class)
                        .extractData(org.mockito.Mockito.mock(ResultSet.class)));

        lock.lock(SESSAO);

        verify(jdbcTemplate).query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class));
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }
}
