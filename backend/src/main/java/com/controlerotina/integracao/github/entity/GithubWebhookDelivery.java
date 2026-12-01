package com.controlerotina.integracao.github.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Delivery já processada do webhook GitHub (idempotência por {@code X-GitHub-Delivery}). */
@Entity
@Table(name = "github_webhook_delivery")
public class GithubWebhookDelivery {

    @Id
    @Column(name = "delivery_id", length = 64)
    private String deliveryId;

    @Column(name = "recebido_em", nullable = false)
    private Instant recebidoEm;

    protected GithubWebhookDelivery() {
    }

    public GithubWebhookDelivery(String deliveryId, Instant recebidoEm) {
        this.deliveryId = deliveryId;
        this.recebidoEm = recebidoEm;
    }

    public String getDeliveryId() {
        return deliveryId;
    }

    public Instant getRecebidoEm() {
        return recebidoEm;
    }
}
