package com.autoworld.spareparts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import org.hibernate.annotations.Check;

@Entity
@Table(name = "lignes_commandes")
@Check(constraints = "quantite > 0 and prix_unitaire > 0")
public class LigneCommande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private CommandePieces commande;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private OffrePiece offre;

    @Column(nullable = false)
    private int quantite;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal prixUnitaire;

    protected LigneCommande() {
    }

    LigneCommande(CommandePieces commande, OffrePiece offre, int quantite, BigDecimal prixUnitaire) {
        this.commande = commande;
        this.offre = offre;
        this.quantite = quantite;
        this.prixUnitaire = prixUnitaire;
    }

    public Long id() {
        return id;
    }

    public OffrePiece offre() {
        return offre;
    }

    public int quantite() {
        return quantite;
    }

    public BigDecimal prixUnitaire() {
        return prixUnitaire;
    }
}
