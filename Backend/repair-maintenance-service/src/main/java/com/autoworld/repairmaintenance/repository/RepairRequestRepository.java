package com.autoworld.repairmaintenance.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.repairmaintenance.domain.RepairRequest;
import com.autoworld.repairmaintenance.domain.RepairRequestStatus;

public interface RepairRequestRepository extends JpaRepository<RepairRequest, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from RepairRequest r where r.id = ?1")
    java.util.Optional<RepairRequest> lockRequest(UUID id);

	List<RepairRequest> findByGarageIdAndStatusIn(UUID garageId, Collection<RepairRequestStatus> statuses);

}
