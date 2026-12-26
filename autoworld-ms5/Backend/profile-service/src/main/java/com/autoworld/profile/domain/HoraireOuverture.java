package com.autoworld.profile.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;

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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Opening hours of a pro: 0..7 rows, one per day. */
@Entity
@Table(name = "horaire_ouverture",
       uniqueConstraints = @UniqueConstraint(columnNames = {"profil_pro_id", "jour"}))
@Getter
@Setter
@NoArgsConstructor
public class HoraireOuverture {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profil_pro_id", nullable = false)
    private ProfilProfessionnel profilPro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DayOfWeek jour;

    @Column(nullable = false)
    private LocalTime ouverture;

    @Column(nullable = false)
    private LocalTime fermeture;
}
