package com.autoworld.spareparts.integration;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = RepairVehicleClient.SERVICE)
public interface RepairVehicleClient {

    String SERVICE = "repair-maintenance-service";

    @GetMapping("/api/repair-requests/{id}")
    RepairRequest find(@PathVariable("id") UUID id);

    record RepairRequest(UUID id, Vehicle vehicle, String problemDescription, String status) {
        public RepairRequest(UUID id, Vehicle vehicle) {
            this(id, vehicle, null, null);
        }
    }
    record Vehicle(String vehicleBrand, String vehicleModel, Integer vehicleYear) {}
}
