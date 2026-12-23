package com.autoworld.professional.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.professional.entity.IncidentDommage;

public interface IncidentDommageRepository extends JpaRepository<IncidentDommage, Long> {

	boolean existsByReservationId(Long reservationId);

	long countByAgenceIdAndTraiteFalse(Long agenceId);

	List<IncidentDommage> findByAgenceId(Long agenceId);

	List<IncidentDommage> findByAgenceIdAndTraiteFalse(Long agenceId);
}
