package com.autoworld.profile.domain;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Personal vehicle of a user ("Mes véhicules"). Read by MS3 (repair) through GET /api/my-vehicles/{id}. */
@Entity
@Table(name = "vehicule_utilisateur")
@Getter
@Setter
@NoArgsConstructor
public class VehiculeUtilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proprietaire_id", nullable = false)
    private ProfilUtilisateur proprietaire;

    @Column(nullable = false, unique = true, length = 20)
    private String immatriculation;

    @Column(unique = true, length = 17)
    private String vin;

    @Column(nullable = false, length = 60)
    private String marque;

    @Column(nullable = false, length = 60)
    private String modele;

    private Integer annee;

    private Integer kilometrage;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;
}
