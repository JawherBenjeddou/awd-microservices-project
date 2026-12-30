package com.autoworld.spareparts.integration;

import feign.Response;
import feign.codec.ErrorDecoder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class VehicleProviderErrorDecoder implements ErrorDecoder {

    @Override
    public Exception decode(String methodKey, Response response) {
        String provider = methodKey.startsWith("SalesVehicleClient#") ? SalesVehicleClient.SERVICE
                : methodKey.startsWith("PaymentClient#") ? PaymentClient.SERVICE : RepairVehicleClient.SERVICE;
        return switch (response.status()) {
            case 401, 403 -> new ResponseStatusException(HttpStatus.valueOf(response.status()), provider + " a refusé cet accès.");
            case 404 -> new VehicleProviderNotFound(provider);
            case 503, 504 -> VehicleProviders.unavailable(provider, null);
            default -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    provider + " a répondu HTTP " + response.status() + ".");
        };
    }
}
