package com.autoworld.spareparts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import org.hibernate.annotations.Check;

@Entity
@Table(name = "offres_pieces")
@Check(constraints = "prix > 0 and stock >= 0")
public class OffrePiece {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Piece piece;

    @Column(nullable = false)
    private long vendeurId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private EtatPiece etat;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal prix;

    @Column(nullable = false)
    private int stock;

    private Long listingId;
    private Boolean desactivee;

    protected OffrePiece() {
    }

    public OffrePiece(Piece piece, long vendeurId, EtatPiece etat, BigDecimal prix, int stock) {
        this.piece = piece;
        this.vendeurId = vendeurId;
        this.etat = etat;
        this.prix = prix;
        this.stock = stock;
    }

    public Long id() {
        return id;
    }

    public Piece piece() {
        return piece;
    }

    public long vendeurId() {
        return vendeurId;
    }

    public EtatPiece etat() {
        return etat;
    }

    public BigDecimal prix() {
        return prix;
    }

    public int stock() {
        return stock;
    }

    public boolean active() {
        return !Boolean.TRUE.equals(desactivee);
    }

    public void associerAnnonce(Long listingId) {
        this.listingId = listingId;
    }

    public void desactiver() {
        desactivee = true;
    }

    public void retirerStock(int quantite) {
        if (!active() || quantite <= 0 || stock < quantite) {
            throw new IllegalStateException("Offre indisponible ou stock insuffisant.");
        }
        stock -= quantite;
    }
}
