package com.controlerotina.usuario.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.controlerotina.planner.motor.MotivoBloco;
import com.controlerotina.integracao.slack.entity.SituacaoConexaoSlack;
import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.entity.TipoHabito;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;
import com.controlerotina.integracao.google.dto.JanelaOcupacaoResponse;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;
import com.controlerotina.marco.entity.TipoMarco;
import com.controlerotina.objetivo.entity.StatusObjetivo;
import com.controlerotina.pendencia.entity.TipoRecursoEspera;
import com.controlerotina.planner.dto.ItemNaoAlocadoResponse;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.Recorrencia;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.xp.entity.TipoXpEvento;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Todos os dados do titular (LGPD, `GET /me/export`). Formato próprio, desacoplado dos DTOs de tela:
 * inclui registros apagados logicamente e arquivados, e liga os domínios só por id.
 * Nunca contém hash de senha nem refresh tokens.
 */
public record ExportResponse(
        int versao,
        Instant geradoEm,
        Conta conta,
        List<TarefaExport> tarefas,
        List<ProjetoExport> projetos,
        List<ReservaProjetoExport> reservasProjeto,
        List<TagExport> tags,
        List<VinculoTagExport> vinculosTag,
        List<HabitoExport> habitos,
        List<HabitoMetricaDiaExport> habitoMetricaDias,
        List<ItemDecidirExport> itensDecidir,
        List<PendenciaExport> pendencias,
        List<ObjetivoExport> objetivos,
        List<VinculoObjetivoExport> vinculosObjetivo,
        List<LancamentoObjetivoExport> lancamentosObjetivo,
        List<CapacidadeSemanalExport> capacidadeSemanal,
        List<CapacidadeOverrideExport> capacidadeOverrides,
        List<JanelaHorarioExport> janelasHorario,
        List<PlanoExport> planos,
        List<BlocoPlanoExport> blocosPlano,
        List<ExecucaoExport> execucoes,
        List<ExecucaoPausaExport> pausasExecucao,
        List<XpEventoExport> eventosXp,
        List<MarcoExport> marcos,
        List<GithubSugestaoExport> githubSugestoes,
        @Nullable GithubInstalacaoExport githubInstalacao,
        @Nullable GoogleCalendarExport googleCalendar,
        @Nullable SlackExport slack,
        @Nullable NotionExport notion
) {

    public static final int VERSAO_ATUAL = 1;

    /** Tipo do item ligado a uma tag ou a um objetivo. */
    public enum TipoItemVinculo { TAREFA, HABITO, PROJETO, DECIDIR }

    /** Conexão com o GitHub App (#104). Sem chave, token nem state. */
    public record GithubInstalacaoExport(long installationId, String conta, Instant conectadoEm) {
    }

    /** Conexão com o Google Calendar. Sem token nem calendarId. */
    public record GoogleCalendarExport(
            SituacaoConexaoGoogle situacao,
            Instant conectadoEm,
            @Nullable JanelaOcupacaoResponse janelaOcupacao,
            List<OcupacaoDiaExport> ocupacao) {
    }

    public record OcupacaoDiaExport(LocalDate data, int minutos) {
    }

    /** Conexão com o Notion. Sem token. */
    public record NotionExport(Instant conectadoEm) {
    }

    /** Conexão com o Slack. Sem token nem IDs do Slack. */
    public record SlackExport(SituacaoConexaoSlack situacao, @Nullable String canal, Instant conectadoEm) {
    }

    /** Sugestão de issue do GitHub (#107). Todos os status. */
    public record GithubSugestaoExport(
            UUID id,
            UUID projetoId,
            String projetoNome,
            String githubRepo,
            int githubIssueNumero,
            long githubIssueId,
            String titulo,
            String corpo,
            String url,
            StatusGithubSugestao status,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record Conta(
            UUID id,
            String email,
            String nome,
            int xpTotal,
            int nivel,
            boolean resumoEmail,
            @Nullable Instant emailVerificadoEm,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record TarefaExport(
            UUID id,
            String titulo,
            @Nullable String descricao,
            Prioridade prioridade,
            @Nullable Instant prazo,
            StatusTarefa status,
            int duracaoMinutos,
            @Nullable UUID projetoId,
            @Nullable UUID parentId,
            int ordem,
            @Nullable Instant finalizadaEm,
            Instant createdAt,
            Instant updatedAt,
            @Nullable Instant deletedAt,
            @Nullable String githubRepo,
            @Nullable Integer githubIssueNumero,
            @Nullable String githubIssueUrl,
            @Nullable Long githubIssueId,
            @Nullable Recorrencia recorrencia,
            boolean recorrenciaCopiarSubtarefas,
            @Nullable String notionPageId
    ) {
    }

    public record ProjetoExport(
            UUID id,
            String nome,
            @Nullable String descricao,
            StatusProjeto status,
            int ordem,
            Instant createdAt,
            Instant updatedAt,
            @Nullable Long githubRepoId,
            @Nullable String githubRepo
    ) {
    }

    public record ReservaProjetoExport(
            UUID id,
            UUID projetoId,
            DiaSemana diaSemana,
            int minutosReservados,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record TagExport(UUID id, String nome, String cor, Instant createdAt, Instant updatedAt) {
    }

    public record VinculoTagExport(UUID tagId, TipoItemVinculo tipo, UUID itemId) {
    }

    public record HabitoExport(
            UUID id,
            String titulo,
            @Nullable String descricao,
            TipoHabito tipo,
            @Nullable Integer duracaoMinutos,
            @Nullable String unidade,
            @Nullable Integer metaDiaria,
            Set<DiaSemana> diasSemana,
            @Nullable LocalTime horarioPreferencial,
            List<Integer> lembretesMinutosAntes,
            StatusHabito status,
            int streakAtual,
            int melhorStreak,
            int ordem,
            Instant createdAt,
            Instant updatedAt,
            @Nullable Instant deletedAt
    ) {
    }

    public record HabitoMetricaDiaExport(
            UUID id,
            UUID habitoId,
            LocalDate data,
            int valor,
            int metaDia,
            int xp,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record ItemDecidirExport(
            UUID id,
            String titulo,
            @Nullable String descricao,
            @Nullable Instant decidirAte,
            @Nullable UUID projetoId,
            @Nullable UUID tarefaId,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record PendenciaExport(
            UUID id,
            TipoRecursoEspera origemTipo,
            UUID origemId,
            TipoRecursoEspera alvoTipo,
            UUID alvoId,
            Instant createdAt
    ) {
    }

    public record ObjetivoExport(
            UUID id,
            String titulo,
            @Nullable String descricao,
            @Nullable LocalDate inicio,
            @Nullable LocalDate prazo,
            StatusObjetivo status,
            @Nullable Instant concluidoEm,
            @Nullable Instant arquivadoEm,
            Instant createdAt,
            Instant updatedAt,
            @Nullable AlvoObjetivoExport alvo
    ) {
    }

    /** Com {@code habitoId}, a unidade é a do hábito e vem nula aqui. */
    public record AlvoObjetivoExport(int valor, @Nullable String unidade, @Nullable UUID habitoId) {
    }

    /** Todos os lançamentos, inclusive os que não contam no período atual. */
    public record LancamentoObjetivoExport(
            UUID id,
            UUID objetivoId,
            LocalDate data,
            int valor,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record VinculoObjetivoExport(UUID objetivoId, TipoItemVinculo tipo, UUID itemId) {
    }

    public record CapacidadeSemanalExport(
            UUID id,
            DiaSemana diaSemana,
            int horas,
            boolean ativo,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CapacidadeOverrideExport(
            UUID id,
            LocalDate data,
            int horas,
            boolean ativo,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record JanelaHorarioExport(
            UUID id,
            DiaSemana diaSemana,
            @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @JsonFormat(pattern = "HH:mm") LocalTime fim
    ) {
    }

    public record PlanoExport(
            UUID id,
            LocalDate data,
            int versao,
            StatusPlano status,
            boolean temConflito,
            @Nullable String mensagem,
            @Nullable UUID propostaId,
            List<ItemNaoAlocadoResponse> itensNaoAlocados,
            Instant geradoEm,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record BlocoPlanoExport(
            UUID id,
            UUID planoId,
            @Nullable UUID tarefaId,
            @Nullable UUID habitoId,
            int duracaoMinutos,
            int ordem,
            @Nullable @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
            boolean foraDaJanela,
            Instant createdAt,
            Instant updatedAt,
            @Nullable MotivoBloco motivo
    ) {
    }

    public record ExecucaoExport(
            UUID id,
            UUID blocoPlanoId,
            StatusExecucao status,
            @Nullable Instant iniciadoEm,
            @Nullable Instant concluidoEm,
            @Nullable Instant abortadoEm,
            @Nullable Integer minutosInformados,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record ExecucaoPausaExport(
            UUID id,
            UUID execucaoId,
            Instant iniciadoEm,
            @Nullable Instant encerradoEm,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record XpEventoExport(UUID id, TipoXpEvento tipo, UUID origemId, int quantidade, Instant createdAt) {
    }

    /** {@code limite} em semanas ou horas, conforme o tipo; objetivo só nos marcos de horas. */
    public record MarcoExport(
            UUID id,
            TipoMarco tipo,
            int limite,
            @Nullable UUID objetivoId,
            LocalDate alcancadoEm,
            Instant createdAt
    ) {
    }
}
