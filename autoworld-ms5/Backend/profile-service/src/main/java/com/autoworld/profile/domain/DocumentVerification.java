package com.autoworld.profile.domain;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/** Supporting document uploaded by a pro (trade register, licence, ID) and reviewed by the admin. */
@Entity
@Table(name = "document_verification")
@Getter
@Setter
@NoArgsConstructor
public class DocumentVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profil_pro_id", nullable = false)
    private ProfilProfessionnel profilPro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TypeDocument type;

    /** Public API URL to download the file (secured: owner or admin). */
    @Column(length = 255)
    private String fichierUrl;

    /** Internal path on disk (never exposed). */
    @Column(nullable = false, length = 500)
    private String cheminStockage;

    @Column(length = 255)
    private String nomFichier;

    @Column(length = 100)
    private String contentType;

    @Column(nullable = false)
    private Instant dateDepot = Instant.now();
}
