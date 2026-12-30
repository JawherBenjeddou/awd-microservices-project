package com.autoworld.repairmaintenance.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.repairmaintenance.domain.AppointmentStatus;
import com.autoworld.repairmaintenance.domain.MaintenanceAppointment;

public interface MaintenanceAppointmentRepository extends JpaRepository<MaintenanceAppointment, UUID> {

	@org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from MaintenanceAppointment a where a.id = ?1")
    java.util.Optional<MaintenanceAppointment> lockAppointment(UUID id);

    boolean existsByRepairRequestIdAndStatusNot(UUID repairRequestId, AppointmentStatus status);

    List<MaintenanceAppointment> findByGarageIdAndStatusIn(UUID garageId, Collection<AppointmentStatus> statuses);

}
