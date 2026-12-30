package com.autoworld.spareparts.integration;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class VehicleProviderNotFound extends ResponseStatusException {

    public VehicleProviderNotFound(String provider) {
        super(HttpStatus.NOT_FOUND, "Ressource introuvable chez " + provider + ".");
    }
}
