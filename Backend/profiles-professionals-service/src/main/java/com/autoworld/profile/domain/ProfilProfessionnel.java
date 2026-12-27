package com.autoworld.profile.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Point;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Professional profile shared by dealers, rental agencies, garages and parts sellers.
 * Verified by an administrator. Position stored as a PostGIS point for "pros near me".
 */
@Entity
@Table(name = "profil_professionnel")
@Getter
@Setter
@NoArgsConstructor
public class ProfilProfessionnel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Public identifier shared with the other services: MS3 stores it as "garageId" and reads the
     * business card with GET /api/business-profiles/{publicId}.
     */
    @Column(unique = true)
    private UUID publicId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proprietaire_id", nullable = false, unique = true)
    private ProfilUtilisateur proprietaire;

    @Column(nullable = false, length = 150)
    private String raisonSociale;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TypePro type;

    @Column(length = 1000)
    private String description;

    @Column(length = 255)
    private String adresse;

    @Column(nullable = false, length = 80)
    private String ville;

    @Column(length = 30)
    private String telephone;

    private Double latitude;

    private Double longitude;

    /** PostGIS geometry (SRID 4326, x = longitude, y = latitude). Kept in sync with latitude/longitude. */
    @Column(columnDefinition = "geometry(Point,4326)")
    private Point location;

    @Column(nullable = false)
    private Double noteMoyenne = 0.0;

    @Column(nullable = false)
    private Integer nombreAvis = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutVerification statut = StatutVerification.EN_ATTENTE;

    @Column(length = 500)
    private String motifDecision;

    private Instant dateDecision;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "profilPro", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dateDepot DESC")
    private List<DocumentVerification> documents = new ArrayList<>();

    @OneToMany(mappedBy = "profilPro", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<HoraireOuverture> horaires = new ArrayList<>();

    @OneToMany(mappedBy = "profilPro", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("debut DESC")
    private List<Promotion> promotions = new ArrayList<>();

    @PrePersist
    void assignPublicId() {
        if (publicId == null) {
            publicId = UUID.randomUUID();
        }
    }

    public boolean isVerifie() {
        return statut == StatutVerification.VERIFIE;
    }
}
