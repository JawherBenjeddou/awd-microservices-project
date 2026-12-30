package com.autoworld.spareparts.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.autoworld.spareparts.domain.CommandePieces;
import com.autoworld.spareparts.domain.StatutCommande;
import com.autoworld.spareparts.integration.Payments;
import com.autoworld.spareparts.repository.CommandePiecesRepository;
import com.autoworld.spareparts.repository.OffrePieceRepository;

@Service
public class PartsEvents {
    public static final String EXCHANGE = "autoworld.events";
    public static final String SHIPPED = "PartOrderShipped";
    public static final String PAYMENT = "PaymentCompleted";
    public static final String REMOVED = "ListingRemoved";

    private final OutboxRepository outbox;
    private final ObjectMapper json;
    private final CommandePiecesRepository commandes;
    private final OffrePieceRepository offres;
    private final ListingRegistry listings;
    private final EntityManager entities;
    private final Payments payments;

    public PartsEvents(OutboxRepository outbox, ObjectMapper json, CommandePiecesRepository commandes,
            OffrePieceRepository offres, ListingRegistry listings, EntityManager entities, Payments payments) {
        this.payments = payments;
        this.outbox = outbox;
        this.json = json;
        this.commandes = commandes;
        this.offres = offres;
        this.listings = listings;
        this.entities = entities;
    }

    @Transactional
    public void shipped(CommandePieces commande) {
        var event = new PartOrderShipped(UUID.randomUUID().toString(), 1, commande.id(),
                commande.acheteurId(), commande.expedition().numeroSuivi(), Instant.now(),
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName());
        try {
            outbox.save(new OutboxEvent(event.eventId(), SHIPPED, json.writeValueAsString(event)));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Impossible de sérialiser l’expédition", ex);
        }
    }

    @Transactional
    public void paymentCompleted(PaymentCompleted event) {
        if (event == null || event.eventId() == null || event.eventId().isBlank() || event.eventId().length() > 64 || event.version() != 1
                || event.orderId() <= 0 || event.paymentId() <= 0 || event.amount() == null) {
            throw new IllegalArgumentException("Événement PaymentCompleted invalide.");
        }
        var commande = commandes.trouverPourExpedition(event.orderId())
                .orElseThrow(() -> new IllegalArgumentException("Commande inconnue."));
        if (commande.total().compareTo(event.amount()) != 0) {
            throw new IllegalArgumentException("Montant de paiement incompatible.");
        }
        if (commande.paiementId() != null && commande.paiementId() == event.paymentId()
                && (commande.statut() == StatutCommande.PAYEE || commande.statut() == StatutCommande.EXPEDIEE
                || commande.statut() == StatutCommande.LIVREE)) {
            return;
        }
        if (commande.statut() == StatutCommande.ANNULEE) {
            // Payée au moment où elle était annulée : rien n'est livré, MS6 rembourse. Sans effet
            // sur un paiement déjà remboursé par l'annulation.
            payments.cloturer(event.paymentId());
            return;
        }
        if (commande.statut() != StatutCommande.EN_ATTENTE_PAIEMENT) {
            throw new IllegalStateException("La commande n’attend pas de paiement.");
        }
        // The unique payment and event identifiers prevent applying a payment to two orders.
        entities.persist(new PaymentReceipt(event.eventId(), event.paymentId(), event.orderId()));
        entities.flush();
        var quantites = new java.util.TreeMap<Long, Integer>();
        commande.lignes().forEach(ligne -> quantites.merge(ligne.offre().id(), ligne.quantite(), Math::addExact));
        if (quantites.isEmpty()) {
            throw new IllegalStateException("Commande sans lignes.");
        }
        var verrouillees = offres.verrouiller(quantites.keySet());
        if (verrouillees.size() != quantites.size()) {
            throw new IllegalStateException("Offre introuvable.");
        }
        // Les lignes de la commande ont déjà chargé ces offres, avant le verrou, et Hibernate garde
        // l'état de la première lecture : elles sont relues maintenant que personne ne peut les modifier.
        verrouillees.forEach(entities::refresh);
        if (verrouillees.stream().anyMatch(offre -> !offre.active() || offre.stock() < quantites.get(offre.id()))) {
            throw new StockEpuise(event.orderId());
        }
        verrouillees.forEach(offre -> offre.retirerStock(quantites.get(offre.id())));
        commande.confirmerPaiement(event.paymentId());
    }

    /**
     * Le stock a été vendu entre la commande et son paiement : la commande est annulée et MS6
     * rembourse le paiement. Si MS6 ne répond pas, rien n'est annulé et le message part en lettre morte.
     */
    @Transactional
    public void annulerFauteDeStock(PaymentCompleted event) {
        var commande = commandes.trouverPourExpedition(event.orderId()).orElse(null);
        if (commande == null || commande.statut() != StatutCommande.EN_ATTENTE_PAIEMENT) {
            return;
        }
        commande.annuler();
        payments.cloturer(event.paymentId());
    }

    /** Une offre de la commande n'a plus assez de stock au moment du paiement. */
    public static class StockEpuise extends IllegalStateException {
        public StockEpuise(long orderId) {
            super("Stock épuisé pour la commande " + orderId + ".");
        }
    }

    @Transactional
    public void listingRemoved(ListingRemoved event) {
        if (event == null || event.eventId() == null || event.eventId().isBlank() || event.version() != 1
                || event.listingId() <= 0) {
            throw new IllegalArgumentException("Événement ListingRemoved invalide.");
        }
        listings.lock(event.listingId()).remove();
        offres.trouverParAnnonce(event.listingId()).forEach(offre -> offre.desactiver());
    }

    public record PartOrderShipped(String eventId, int version, long orderId, long buyerId,
                                   String trackingNumber, Instant occurredAt, String actorSub) {}
    public record PaymentCompleted(String eventId, int version, long orderId, long paymentId, BigDecimal amount) {}
    public record ListingRemoved(String eventId, int version, long listingId) {}
}
