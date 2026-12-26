package com.autoworld.profile.domain;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Business profile of a user. The identity (login, password, roles) stays in Keycloak;
 * the link is made through keycloakId (= "sub" claim of the JWT).
 */
@Entity
@Table(name = "profil_utilisateur")
@Getter
@Setter
@NoArgsConstructor
public class ProfilUtilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false, length = 64)
    private String keycloakId;

    @Column(nullable = false, length = 80)
    private String nom;

    @Column(nullable = false, length = 80)
    private String prenom;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(length = 80)
    private String ville;

    @Column(length = 30)
    private String telephone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeCompte typeCompte = TypeCompte.PARTICULIER;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;
}
