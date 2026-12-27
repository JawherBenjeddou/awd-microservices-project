package com.autoworld.profile.domain;

import java.time.LocalDate;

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

/** Promotion published by a pro (e.g. "-20% vidange en mars"). */
@Entity
@Table(name = "promotion")
@Getter
@Setter
@NoArgsConstructor
public class Promotion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profil_pro_id", nullable = false)
    private ProfilProfessionnel profilPro;

    @Column(nullable = false, length = 120)
    private String titre;

    @Column(length = 500)
    private String description;

    private Integer pourcentageRemise;

    @Column(nullable = false)
    private LocalDate debut;

    @Column(nullable = false)
    private LocalDate fin;

    @Column(nullable = false)
    private boolean active = true;

    /** Active flag set AND today inside [debut, fin]. */
    public boolean isEnCours() {
        LocalDate today = LocalDate.now();
        return active && !today.isBefore(debut) && !today.isAfter(fin);
    }
}
