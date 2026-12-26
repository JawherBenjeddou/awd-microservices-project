package com.autoworld.profile.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.profile.domain.ProfilUtilisateur;

public interface ProfilUtilisateurRepository extends JpaRepository<ProfilUtilisateur, Long> {

    Optional<ProfilUtilisateur> findByKeycloakId(String keycloakId);

    boolean existsByKeycloakId(String keycloakId);

    boolean existsByEmailIgnoreCase(String email);
}
