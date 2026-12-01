package com.controlerotina.integracao.github.repository;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.integracao.github.entity.GithubWebhookDelivery;

public interface GithubWebhookDeliveryRepository extends JpaRepository<GithubWebhookDelivery, String> {

    /**
     * Insere o delivery se ainda não existir. Retorna 1 quando gravou, 0 em redelivery.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO github_webhook_delivery (delivery_id, recebido_em)
            VALUES (:deliveryId, :recebidoEm)
            ON CONFLICT (delivery_id) DO NOTHING
            """, nativeQuery = true)
    int registrarSeNovo(@Param("deliveryId") String deliveryId, @Param("recebidoEm") Instant recebidoEm);
}
