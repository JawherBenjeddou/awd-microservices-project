package com.autoworld.spareparts.integration;

import java.math.BigDecimal;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Module Paiements de MS6 (interaction-service, Node.js), trouvé dans Eureka. La Gateway refuse ces
 * deux appels à un navigateur : seuls les microservices ouvrent ou clôturent un paiement.
 */
@FeignClient(name = PaymentClient.SERVICE)
public interface PaymentClient {

    String SERVICE = "interaction-service";

    @PostMapping("/api/payments")
    Paiement ouvrir(@RequestBody Demande demande);

    /** Rembourse un paiement réglé, ferme un paiement en attente. Répéter l'appel est sans effet. */
    @PostMapping("/api/payments/{id}/refund")
    Paiement rembourser(@PathVariable("id") long paiementId);

    record Demande(long commandeId, String clientId, BigDecimal montant, String description) {}

    record Paiement(Long paiementId, String statut) {}
}
