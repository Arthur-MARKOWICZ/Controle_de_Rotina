package com.controlerotina.usuario.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Só as colunas alteradas: salvar a conta não pode desfazer a marca de envio feita pelo job.
@DynamicUpdate
@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 255)
    private String senhaHash;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(name = "xp_total", nullable = false)
    private int xpTotal;

    @Column(nullable = false)
    private int nivel;

    @Column(name = "resumo_email", nullable = false)
    private boolean resumoEmail;

    @Column(name = "resumo_email_enviado_em")
    private LocalDate resumoEmailEnviadoEm;

    @Column(name = "email_verificado_em")
    private Instant emailVerificadoEm;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Usuario() {
    }

    public Usuario(UUID id, String email, String senhaHash, String nome, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.email = email;
        this.senhaHash = senhaHash;
        this.nome = nome;
        this.xpTotal = 0;
        this.nivel = 1;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void atualizar(String nome, String email, String senhaHash, Instant updatedAt) {
        if (nome != null) {
            this.nome = nome;
        }
        if (email != null) {
            // O endereço novo ainda não é verificado: um erro de digitação mandaria tarefas a um estranho.
            if (!email.equals(this.email)) {
                this.resumoEmail = false;
                this.emailVerificadoEm = null;
            }
            this.email = email;
        }
        if (senhaHash != null) {
            this.senhaHash = senhaHash;
        }
        this.updatedAt = updatedAt;
    }

    /** Mantém a data da primeira confirmação do endereço atual. */
    public void confirmarEmail(Instant agora) {
        if (emailVerificadoEm == null) {
            this.emailVerificadoEm = agora;
        }
    }

    public boolean isEmailVerificado() {
        return emailVerificadoEm != null;
    }

    public Instant getEmailVerificadoEm() {
        return emailVerificadoEm;
    }

    public void desligarResumoEmail() {
        this.resumoEmail = false;
    }

    public void atualizarProgressoXp(int xpTotal, int nivel, Instant updatedAt) {
        this.xpTotal = xpTotal;
        this.nivel = nivel;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getSenhaHash() {
        return senhaHash;
    }

    public String getNome() {
        return nome;
    }

    public int getXpTotal() {
        return xpTotal;
    }

    public int getNivel() {
        return nivel;
    }

    public boolean isResumoEmail() {
        return resumoEmail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
