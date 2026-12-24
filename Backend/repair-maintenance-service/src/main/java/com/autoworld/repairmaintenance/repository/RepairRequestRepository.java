package com.autoworld.repairmaintenance.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.repairmaintenance.domain.RepairRequest;
import com.autoworld.repairmaintenance.domain.RepairRequestStatus;

public interface RepairRequestRepository extends JpaRepository<RepairRequest, UUID> {

	List<RepairRequest> findByGarageIdAndStatusIn(UUID garageId, Collection<RepairRequestStatus> statuses);

}
