package com.autoworld.repairmaintenance.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.repairmaintenance.domain.GarageService;

public interface GarageServiceRepository extends JpaRepository<GarageService, UUID> {

	List<GarageService> findByGarageId(UUID garageId);

}
