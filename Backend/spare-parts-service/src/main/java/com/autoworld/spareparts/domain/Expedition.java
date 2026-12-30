package com.autoworld.spareparts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "expeditions")
public class Expedition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(nullable = false, unique = true)
    private CommandePieces commande;

    @Column(nullable = false, length = 100)
    private String transporteur;

    @Column(nullable = false, length = 100)
    private String numeroSuivi;

    @Column(nullable = false)
    private Instant dateExpedition;

    @Column(nullable = false)
    private LocalDate livraisonPrevue;

    protected Expedition() {
    }

    Expedition(CommandePieces commande, String transporteur, String numeroSuivi, Instant dateExpedition, LocalDate livraisonPrevue) {
        this.commande = commande;
        this.transporteur = transporteur;
        this.numeroSuivi = numeroSuivi;
        this.dateExpedition = dateExpedition;
        this.livraisonPrevue = livraisonPrevue;
    }

    public Long id() {
        return id;
    }

    public String transporteur() {
        return transporteur;
    }

    public String numeroSuivi() {
        return numeroSuivi;
    }

    public Instant dateExpedition() {
        return dateExpedition;
    }

    public LocalDate livraisonPrevue() {
        return livraisonPrevue;
    }
}
