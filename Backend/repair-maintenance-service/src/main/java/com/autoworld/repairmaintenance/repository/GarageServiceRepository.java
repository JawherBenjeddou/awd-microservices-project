package com.autoworld.repairmaintenance.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.repairmaintenance.domain.GarageService;

public interface GarageServiceRepository extends JpaRepository<GarageService, UUID> {

	@org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from GarageService s where s.garageId = ?1 order by s.id")
    List<GarageService> lockGarage(UUID garageId);

    List<GarageService> findByGarageId(UUID garageId);

}
