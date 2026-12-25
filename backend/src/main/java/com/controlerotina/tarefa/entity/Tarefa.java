package com.controlerotina.tarefa.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "tarefa")
public class Tarefa {


    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(nullable = false, length = 120)
    private String titulo;

    @Column(nullable = false, length = 2000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Prioridade prioridade;

    @Column
    private Instant prazo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusTarefa status;

    @Column(name = "duracao_minutos", nullable = false)
    private int duracaoMinutos;

    @Column(name = "projeto_id")
    private UUID projetoId;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(nullable = false)
    private int ordem;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "finalizada_em")
    private Instant finalizadaEm;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "github_repo", length = 140)
    private String githubRepo;

    @Column(name = "github_issue_numero")
    private Integer githubIssueNumero;

    @Column(name = "github_issue_url", length = 500)
    private String githubIssueUrl;

    @Column(name = "github_issue_id")
    private Long githubIssueId;

    /** Código da última falha da criação automática de issue; nulo sem falha (ou depois de vincular). */
    @Column(name = "github_issue_auto_erro", length = 30)
    private String githubIssueAutoErro;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Recorrencia recorrencia;

    @Column(name = "recorrencia_copiar_subtarefas", nullable = false)
    private boolean recorrenciaCopiarSubtarefas;

    /** Dia do mês pretendido pela recorrência mensal. */
    @Column(name = "recorrencia_dia_mes")
    private Short recorrenciaDiaMes;

    /** Ocorrência que gerou esta; única no banco. */
    @Column(name = "recorrencia_anterior_id")
    private UUID recorrenciaAnteriorId;

    /** Página de origem no Notion; nula fora da importação. */
    @Column(name = "notion_page_id", length = 64)
    private String notionPageId;

    protected Tarefa() {
    }

    public Tarefa(
            UUID id,
            UUID usuarioId,
            String titulo,
            String descricao,
            Prioridade prioridade,
            Instant prazo,
            StatusTarefa status,
            int duracaoMinutos,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.titulo = titulo;
        this.descricao = descricao;
        this.prioridade = prioridade;
        this.prazo = prazo;
        this.status = status;
        this.duracaoMinutos = duracaoMinutos;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getDescricao() {
        return descricao;
    }

    public Prioridade getPrioridade() {
        return prioridade;
    }

    public Instant getPrazo() {
        return prazo;
    }

    public StatusTarefa getStatus() {
        return status;
    }

    public int getDuracaoMinutos() {
        return duracaoMinutos;
    }

    public UUID getProjetoId() {
        return projetoId;
    }

    public UUID getParentId() {
        return parentId;
    }

    public int getOrdem() {
        return ordem;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    /** Instante em que passou a FINALIZADA; nulo fora desse status ou se finalizada antes do registro existir. */
    public Instant getFinalizadaEm() {
        return finalizadaEm;
    }

    /** Repositório {@code owner/nome} em minúsculas; nulo sem vínculo com issue. */
    public String getGithubRepo() {
        return githubRepo;
    }

    public Integer getGithubIssueNumero() {
        return githubIssueNumero;
    }

    public String getGithubIssueUrl() {
        return githubIssueUrl;
    }

    /** Id global da issue no GitHub; nulo sem vínculo. */
    public Long getGithubIssueId() {
        return githubIssueId;
    }

    public String getGithubIssueAutoErro() {
        return githubIssueAutoErro;
    }

    /**
     * Liga a tarefa a uma issue do GitHub. Único ponto de escrita do vínculo; não há como trocá-lo.
     * A unicidade por usuário (inclusive com tarefa apagada) é garantida pelo banco.
     *
     * @throws IllegalArgumentException repo fora de {@code owner/nome}, número/id menor que 1 ou URL fora de {@code https://github.com/}
     * @throws IllegalStateException se a tarefa já está vinculada
     */
    public void vincularIssueGithub(String repo, int numero, String url, long issueId, Instant updatedAt) {
        if (githubRepo != null) {
            throw new IllegalStateException("Tarefa já vinculada a uma issue do GitHub.");
        }
        VinculoIssueGithub vinculo = VinculoIssueGithub.validar(repo, numero, url, issueId);
        this.githubRepo = vinculo.repo();
        this.githubIssueNumero = vinculo.numero();
        this.githubIssueUrl = vinculo.url();
        this.githubIssueId = vinculo.issueId();
        this.githubIssueAutoErro = null;
        this.updatedAt = updatedAt;
    }

    public Recorrencia getRecorrencia() {
        return recorrencia;
    }

    public boolean isRecorrenciaCopiarSubtarefas() {
        return recorrenciaCopiarSubtarefas;
    }

    public Integer getRecorrenciaDiaMes() {
        return recorrenciaDiaMes == null ? null : recorrenciaDiaMes.intValue();
    }

    /** Sem regra, a opção de copiar e o dia âncora são limpos. */
    public void definirRecorrencia(Recorrencia recorrencia, boolean copiarSubtarefas, Integer diaMes) {
        this.recorrencia = recorrencia;
        this.recorrenciaCopiarSubtarefas = recorrencia != null && copiarSubtarefas;
        this.recorrenciaDiaMes = recorrencia == null || diaMes == null ? null : diaMes.shortValue();
    }

    public void definirRecorrenciaAnterior(UUID recorrenciaAnteriorId) {
        this.recorrenciaAnteriorId = recorrenciaAnteriorId;
    }

    public String getNotionPageId() {
        return notionPageId;
    }

    public void vincularPaginaNotion(String pageId) {
        this.notionPageId = pageId;
    }

    public void atualizar(
            String titulo,
            String descricao,
            Prioridade prioridade,
            Instant prazo,
            StatusTarefa status,
            Integer duracaoMinutos,
            Instant updatedAt
    ) {
        if (titulo != null) {
            this.titulo = titulo;
        }
        if (descricao != null) {
            this.descricao = descricao;
        }
        if (prioridade != null) {
            this.prioridade = prioridade;
        }
        if (prazo != null) {
            this.prazo = prazo;
        }
        if (status != null) {
            if (status != this.status) {
                this.finalizadaEm = status == StatusTarefa.FINALIZADA ? updatedAt : null;
            }
            this.status = status;
        }
        if (duracaoMinutos != null) {
            this.duracaoMinutos = duracaoMinutos;
        }
        this.updatedAt = updatedAt;
    }

    public void definirProjetoId(UUID projetoId, Instant updatedAt) {
        this.projetoId = projetoId;
        this.updatedAt = updatedAt;
    }

    /** Remove o prazo. Tarefa atrasada volta a pendente, porque atraso exige prazo vencido. */
    public void limparPrazo(Instant updatedAt) {
        this.prazo = null;
        if (this.status == StatusTarefa.ATRASADA) {
            this.status = StatusTarefa.PENDENTE;
        }
        this.updatedAt = updatedAt;
    }

    public void definirParentId(UUID parentId) {
        this.parentId = parentId;
    }

    public void definirOrdem(int ordem, Instant updatedAt) {
        this.ordem = ordem;
        this.updatedAt = updatedAt;
    }

    public void softDelete(Instant deletedAt) {
        this.deletedAt = deletedAt;
        this.updatedAt = deletedAt;
    }

    public void restore(Instant updatedAt) {
        this.deletedAt = null;
        this.updatedAt = updatedAt;
    }
}
