package com.controlerotina.marco;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.usuario.DadosUsuarioSeeder;

/** Massa dos ITs de marcos, gravada direto no banco. */
public final class MarcoCenario {

    /** Linha gravada em {@code marco}. */
    public record Gravado(UUID id, String tipo, UUID objetivoId, int limite, LocalDate alcancadoEm) {
    }

    private final JdbcTemplate jdbc;

    public MarcoCenario(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Apaga os dados de todos os usuários, na ordem das FKs. */
    public void limpar() {
        for (String tabela : List.of("marco", "xp_evento", "execucao", "bloco_plano", "plano", "objetivo",
                "tarefa", "usuario")) {
            jdbc.update("DELETE FROM " + tabela);
        }
    }

    public UUID usuario() {
        return new DadosUsuarioSeeder(jdbc).criarUsuario("marco-" + UUID.randomUUID() + "@email.com");
    }

    // ---------- semanas ----------

    /** 3 dias (seg a qua) de plano aprovado com 100 minutos cada, todos concluídos. */
    public void semanaCumprida(UUID usuario, LocalDate segunda) {
        for (int i = 0; i < 3; i++) {
            diaAprovado(usuario, segunda.plusDays(i), 100, 0);
        }
    }

    /** 3 dias (seg a qua) de plano aprovado com 100 minutos cada, nada concluído. */
    public void semanaNaoCumprida(UUID usuario, LocalDate segunda) {
        for (int i = 0; i < 3; i++) {
            diaAprovado(usuario, segunda.plusDays(i), 0, 100);
        }
    }

    /** Plano aprovado (versão 1) com um bloco concluído e outro pendente; zero minutos não cria bloco. */
    public void diaAprovado(UUID usuario, LocalDate data, int concluidos, int pendentes) {
        planoComBlocos(usuario, data, 1, "APROVADO", concluidos, pendentes);
    }

    public UUID planoComBlocos(UUID usuario, LocalDate data, int versao, String status, int concluidos, int pendentes) {
        UUID plano = plano(usuario, data, versao, status);
        if (concluidos > 0) {
            blocoDeTarefaNova(usuario, plano, 1, concluidos, "CONCLUIDO", data);
        }
        if (pendentes > 0) {
            blocoDeTarefaNova(usuario, plano, 2, pendentes, null, data);
        }
        return plano;
    }

    public UUID plano(UUID usuario, LocalDate data, int versao, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO plano (id, usuario_id, data, versao, status, tem_conflito, gerado_em, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, false, now(), now(), now())
                """, id, usuario, data, versao, status);
        return id;
    }

    /** Bloco de uma tarefa nova sem objetivo; {@code execucao} nula deixa o bloco sem execução. */
    public void blocoDeTarefaNova(UUID usuario, UUID plano, int ordem, int minutos, String execucao, LocalDate dia) {
        bloco(usuario, plano, tarefa(usuario, 60, "PENDENTE", null), ordem, minutos, execucao, dia);
    }

    private void bloco(UUID usuario, UUID plano, UUID tarefa, int ordem, int minutos, String execucao, LocalDate dia) {
        UUID bloco = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO bloco_plano (id, plano_id, tarefa_id, duracao_minutos, ordem, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, now(), now())
                """, bloco, plano, tarefa, minutos, ordem);
        if (execucao == null) {
            return;
        }
        Timestamp quando = Timestamp.from(meioDia(dia));
        boolean concluida = "CONCLUIDO".equals(execucao);
        jdbc.update("""
                INSERT INTO execucao (id, usuario_id, bloco_plano_id, status, iniciado_em, concluido_em, abortado_em,
                                      created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, now(), now())
                """, UUID.randomUUID(), usuario, bloco, execucao, quando,
                concluida ? quando : null, concluida ? null : quando);
    }

    // ---------- horas ----------

    public UUID objetivo(UUID usuario, String titulo) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO objetivo (id, usuario_id, titulo, status, created_at, updated_at)
                VALUES (?, ?, ?, 'ATIVO', now(), now())
                """, id, usuario, titulo);
        return id;
    }

    public void arquivar(UUID objetivo) {
        jdbc.update("UPDATE objetivo SET status = 'ARQUIVADO', arquivado_em = now() WHERE id = ?", objetivo);
    }

    /** Tarefa finalizada ao meio-dia BRT de {@code dia}; {@code dia} nulo deixa a finalização sem data. */
    public UUID tarefaFinalizada(UUID usuario, int minutos, LocalDate dia, UUID... objetivos) {
        UUID tarefa = tarefa(usuario, minutos, "FINALIZADA", dia);
        for (UUID objetivo : objetivos) {
            vincular(objetivo, tarefa);
        }
        return tarefa;
    }

    /** Tarefa em progresso, sem saldo de finalização: só os blocos concluídos contam. */
    public UUID tarefaEmProgresso(UUID usuario, int minutos, UUID objetivo) {
        UUID tarefa = tarefa(usuario, minutos, "EM_PROGRESSO", null);
        vincular(objetivo, tarefa);
        return tarefa;
    }

    /** Execução avulsa: conta horas do objetivo e não entra na semana cumprida. */
    public void executarAvulsa(UUID usuario, UUID tarefa, int minutos, LocalDate dia) {
        bloco(usuario, plano(usuario, dia, 1, "TAREFA_AVULSA"), tarefa, 1, minutos, "CONCLUIDO", dia);
    }

    public void vincular(UUID objetivo, UUID tarefa) {
        jdbc.update("INSERT INTO objetivo_tarefa (objetivo_id, tarefa_id) VALUES (?, ?)", objetivo, tarefa);
    }

    public void desvincular(UUID objetivo, UUID tarefa) {
        jdbc.update("DELETE FROM objetivo_tarefa WHERE objetivo_id = ? AND tarefa_id = ?", objetivo, tarefa);
    }

    private UUID tarefa(UUID usuario, int minutos, String status, LocalDate finalizadaEm) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, status, duracao_minutos,
                                    finalizada_em, created_at, updated_at)
                VALUES (?, ?, 'Tarefa', '', 'MEDIA', ?, ?, ?, now(), now())
                """, id, usuario, status, minutos,
                finalizadaEm == null ? null : Timestamp.from(meioDia(finalizadaEm)));
        return id;
    }

    // ---------- marcos ----------

    public UUID marcoSemanas(UUID usuario, int limite, LocalDate alcancadoEm) {
        return marco(usuario, "SEMANAS_CUMPRIDAS", null, limite, alcancadoEm);
    }

    public UUID marcoHoras(UUID usuario, UUID objetivo, int limite, LocalDate alcancadoEm) {
        return marco(usuario, "HORAS_OBJETIVO", objetivo, limite, alcancadoEm);
    }

    private UUID marco(UUID usuario, String tipo, UUID objetivo, int limite, LocalDate alcancadoEm) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO marco (id, usuario_id, tipo, objetivo_id, limite, alcancado_em, created_at)
                VALUES (?, ?, ?, ?, ?, ?, now())
                """, id, usuario, tipo, objetivo, limite, alcancadoEm);
        return id;
    }

    /** Marcos do usuário por tipo, objetivo e limite. */
    public List<Gravado> marcos(UUID usuario) {
        return jdbc.query("""
                SELECT id, tipo, objetivo_id, limite, alcancado_em FROM marco
                 WHERE usuario_id = ? ORDER BY tipo, objetivo_id, limite
                """, (rs, i) -> new Gravado(rs.getObject("id", UUID.class), rs.getString("tipo"),
                rs.getObject("objetivo_id", UUID.class), rs.getInt("limite"),
                rs.getObject("alcancado_em", LocalDate.class)), usuario);
    }

    private static Instant meioDia(LocalDate dia) {
        return dia.atTime(12, 0).atZone(PeriodoBRT.ZONE).toInstant();
    }
}
