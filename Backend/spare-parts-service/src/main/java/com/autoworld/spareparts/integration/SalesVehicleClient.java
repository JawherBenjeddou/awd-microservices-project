package com.autoworld.spareparts.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = SalesVehicleClient.SERVICE, fallbackFactory = SalesVehicleFallback.class)
public interface SalesVehicleClient {

    String SERVICE = "vehicle-sales-service";

    @GetMapping("/api/listings/{id}")
    Listing find(@PathVariable("id") long id);

    record Listing(Long id, Vehicle vehicule) {}
    record Vehicle(String marque, String modele, Integer annee) {}
}
