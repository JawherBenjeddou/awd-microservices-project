package com.autoworld.spareparts.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "commandes_pieces")
public class CommandePieces {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long acheteurId;

    @Column(nullable = false)
    private Instant dateCommande;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    private Long paiementId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private StatutCommande statut;

    @OneToMany(mappedBy = "commande", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<LigneCommande> lignes = new ArrayList<>();

    @OneToOne(mappedBy = "commande", cascade = CascadeType.PERSIST)
    private Expedition expedition;

    protected CommandePieces() {
    }

    public CommandePieces(long acheteurId, Instant dateCommande, BigDecimal total, Long paiementId, StatutCommande statut) {
        this.acheteurId = acheteurId;
        this.dateCommande = dateCommande;
        this.total = total;
        this.paiementId = paiementId;
        this.statut = statut;
    }

    public Long id() {
        return id;
    }

    public long acheteurId() {
        return acheteurId;
    }

    public Instant dateCommande() {
        return dateCommande;
    }

    public BigDecimal total() {
        return total;
    }

    public Long paiementId() {
        return paiementId;
    }

    public StatutCommande statut() {
        return statut;
    }

    public List<LigneCommande> lignes() {
        return lignes;
    }

    public Expedition expedition() {
        return expedition;
    }

    public void ajouterLigne(OffrePiece offre, int quantite) {
        lignes.add(new LigneCommande(this, offre, quantite, offre.prix()));
    }

    public void expedier(String transporteur, String numeroSuivi, LocalDate livraisonPrevue) {
        if (statut != StatutCommande.PAYEE || paiementId == null) {
            throw new IllegalStateException("Seule une commande payée peut être expédiée.");
        }
        expedition = new Expedition(this, transporteur, numeroSuivi, Instant.now(), livraisonPrevue);
        statut = StatutCommande.EXPEDIEE;
    }

    /** MS6 a ouvert le paiement : la commande attend son règlement. */
    public void rattacherPaiement(long idPaiement) {
        if (statut != StatutCommande.EN_ATTENTE_PAIEMENT || paiementId != null || idPaiement <= 0) {
            throw new IllegalStateException("Paiement déjà rattaché ou commande close.");
        }
        paiementId = idPaiement;
    }

    public void annuler() {
        if (statut != StatutCommande.EN_ATTENTE_PAIEMENT) {
            throw new IllegalStateException("Seule une commande en attente de paiement peut être annulée.");
        }
        statut = StatutCommande.ANNULEE;
    }

    public void livrer() {
        if (statut != StatutCommande.EXPEDIEE) {
            throw new IllegalStateException("Seule une commande expédiée peut être reçue.");
        }
        statut = StatutCommande.LIVREE;
    }

    public void confirmerPaiement(long idPaiement) {
        if (statut != StatutCommande.EN_ATTENTE_PAIEMENT || idPaiement <= 0
                || (paiementId != null && paiementId != idPaiement)) {
            throw new IllegalStateException("Paiement incompatible avec la commande.");
        }
        paiementId = idPaiement;
        statut = StatutCommande.PAYEE;
    }
}
