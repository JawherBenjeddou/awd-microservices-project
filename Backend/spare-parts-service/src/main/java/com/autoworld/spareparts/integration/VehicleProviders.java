package com.autoworld.spareparts.integration;

import feign.RetryableException;
import feign.codec.DecodeException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VehicleProviders {

    private final SalesVehicleClient sales;
    private final RepairVehicleClient repairs;

    public VehicleProviders(SalesVehicleClient sales, RepairVehicleClient repairs) {
        this.sales = sales;
        this.repairs = repairs;
    }

    public Vehicle listing(long id) {
        String provider = SalesVehicleClient.SERVICE;
        var listing = request(provider, () -> sales.find(id));
        if (listing == null || !Long.valueOf(id).equals(listing.id()) || listing.vehicule() == null) {
            throw incompatible(provider, null);
        }
        var vehicle = listing.vehicule();
        return validated(provider, Long.toString(id), vehicle.marque(), vehicle.modele(), vehicle.annee());
    }

    public Vehicle repairRequest(UUID id) {
        return repairContext(id).vehicle();
    }

    public RepairContext repairContext(UUID id) {
        String provider = RepairVehicleClient.SERVICE;
        var repair = request(provider, () -> repairs.find(id));
        if (repair == null || !id.equals(repair.id()) || repair.vehicle() == null) {
            throw incompatible(provider, null);
        }
        var vehicle = repair.vehicle();
        return new RepairContext(validated(provider, id.toString(), vehicle.vehicleBrand(),
                vehicle.vehicleModel(), vehicle.vehicleYear()), repair.problemDescription(), repair.status());
    }

    private static Vehicle validated(String provider, String id, String brand, String model, Integer year) {
        if (brand == null || brand.isBlank() || model == null || model.isBlank()
                || year == null || year < 1886 || year > 2200) {
            throw incompatible(provider, null);
        }
        return new Vehicle(provider, id, brand.trim(), model.trim(), year);
    }

    private static <T> T request(String provider, Supplier<T> call) {
        try {
            return call.get();
        } catch (RuntimeException error) {
            throw translate(provider, error);
        }
    }

    static RuntimeException translate(String provider, Throwable error) {
        if (error instanceof NoFallbackAvailableException && error.getCause() != null) {
            return translate(provider, error.getCause());
        }
        if (error instanceof DecodeException) {
            return incompatible(provider, error);
        }
        if (error instanceof RetryableException || error instanceof TimeoutException
                || error instanceof CallNotPermittedException) {
            return unavailable(provider, error);
        }
        return error instanceof RuntimeException runtime ? runtime : new IllegalStateException(error);
    }

    static ResponseStatusException unavailable(String provider, Throwable cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, provider + " indisponible.", cause);
    }

    private static ResponseStatusException incompatible(String provider, Throwable cause) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Réponse véhicule incompatible ou incomplète chez " + provider + ".", cause);
    }

    public record Vehicle(String fournisseur, String sourceId, String marque, String modele, int annee) {}
    public record RepairContext(Vehicle vehicle, String description, String statut) {}
}
