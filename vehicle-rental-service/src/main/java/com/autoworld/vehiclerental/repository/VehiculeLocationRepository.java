package com.autoworld.vehiclerental.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.VehiculeLocation;

public interface VehiculeLocationRepository extends JpaRepository<VehiculeLocation, Long> {
	boolean existsByAgenceId(Long agenceId);
	@Query(value = "select * from vehicules_location where id = :vehiculeId for update", nativeQuery = true)
	Optional<VehiculeLocation> verrouillerPourReservation(@Param("vehiculeId") Long vehiculeId);
	List<VehiculeLocation> findByActif(boolean actif);
	List<VehiculeLocation> findByActifTrueAndVilleIgnoreCase(String ville);
	List<VehiculeLocation> findByActifTrueAndVilleIgnoreCaseAndCategorie(String ville, CategorieLocation categorie);
}
