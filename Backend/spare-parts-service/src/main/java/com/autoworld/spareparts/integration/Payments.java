package com.autoworld.spareparts.integration;

import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Paiement d'une commande de pièces dans MS6. Toute panne de MS6 devient un 503 sans écriture. */
@Service
public class Payments {

    private static final Logger LOG = LoggerFactory.getLogger(Payments.class);

    private final PaymentClient client;

    public Payments(PaymentClient client) {
        this.client = client;
    }

    /** Ouvre le paiement de la commande et renvoie son identifiant dans MS6. */
    public long ouvrir(long commandeId, long acheteurId, BigDecimal montant) {
        try {
            var paiement = client.ouvrir(new PaymentClient.Demande(commandeId, Long.toString(acheteurId), montant,
                    "Commande de pièces n° " + commandeId));
            if (paiement == null || paiement.paiementId() == null || paiement.paiementId() <= 0) {
                throw new IllegalStateException("Réponse de paiement incomplète.");
            }
            return paiement.paiementId();
        } catch (RuntimeException error) {
            LOG.warn("Ouverture du paiement MS6 impossible ({})", error.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "L’initiation du paiement MS6 est indisponible : la commande n’est pas enregistrée.", error);
        }
    }

    /** Clôt le paiement d'une commande annulée : remboursé s'il était réglé, fermé sinon. */
    public void cloturer(long paiementId) {
        try {
            client.rembourser(paiementId);
        } catch (RuntimeException error) {
            LOG.warn("Clôture du paiement MS6 {} impossible ({})", paiementId, error.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le paiement MS6 est indisponible : la commande reste inchangée.", error);
        }
    }
}
