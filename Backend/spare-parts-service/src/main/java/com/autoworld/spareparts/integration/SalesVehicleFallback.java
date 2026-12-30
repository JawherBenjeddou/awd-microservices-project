package com.autoworld.spareparts.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SalesVehicleFallback implements FallbackFactory<SalesVehicleClient> {

    private static final Logger LOG = LoggerFactory.getLogger(SalesVehicleFallback.class);

    @Override
    public SalesVehicleClient create(Throwable cause) {
        RuntimeException failure = VehicleProviders.translate(SalesVehicleClient.SERVICE, cause);
        if (failure instanceof ResponseStatusException response
                && response.getStatusCode().equals(HttpStatus.SERVICE_UNAVAILABLE)) {
            LOG.warn("Fallback Feign MS1 ({})", cause.getClass().getSimpleName());
        }
        return id -> { throw failure; };
    }
}
