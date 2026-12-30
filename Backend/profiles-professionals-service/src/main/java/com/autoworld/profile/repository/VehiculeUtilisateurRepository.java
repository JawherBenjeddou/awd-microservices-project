package com.autoworld.profile.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.profile.domain.VehiculeUtilisateur;

public interface VehiculeUtilisateurRepository extends JpaRepository<VehiculeUtilisateur, Long> {

    List<VehiculeUtilisateur> findByProprietaireKeycloakIdOrderByCreatedAtDesc(String keycloakId);

    Optional<VehiculeUtilisateur> findByVinIgnoreCase(String vin);

    Optional<VehiculeUtilisateur> findByImmatriculationIgnoreCase(String immatriculation);

    boolean existsByImmatriculationIgnoreCase(String immatriculation);

    boolean existsByVinIgnoreCase(String vin);
}
