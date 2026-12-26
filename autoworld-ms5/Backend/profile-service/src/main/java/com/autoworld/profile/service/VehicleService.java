package com.autoworld.profile.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.autoworld.profile.domain.ProfilUtilisateur;
import com.autoworld.profile.domain.VehiculeUtilisateur;
import com.autoworld.profile.dto.DtoMapper;
import com.autoworld.profile.dto.VehicleRequest;
import com.autoworld.profile.dto.VehicleResponse;
import com.autoworld.profile.exception.ApiException;
import com.autoworld.profile.messaging.event.RepairCompletedEvent;
import com.autoworld.profile.messaging.event.VehicleSoldEvent;
import com.autoworld.profile.repository.VehiculeUtilisateurRepository;
import com.autoworld.profile.security.CurrentUser;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class VehicleService {

    private final VehiculeUtilisateurRepository vehicleRepository;
    private final ProfileService profileService;

    /** POST /api/my-vehicles → 201 · 400 · 409 (plate or VIN already registered). */
    public VehicleResponse add(CurrentUser cu, VehicleRequest req) {
        ProfilUtilisateur owner = profileService.requireProfileForAction(cu.keycloakId());
        String plate = normalizePlate(req.immatriculation());
        String vin = normalizeVin(req.vin());
        if (vehicleRepository.existsByImmatriculationIgnoreCase(plate)) {
            throw ApiException.conflict("Immatriculation déjà enregistrée");
        }
        if (vin != null && vehicleRepository.existsByVinIgnoreCase(vin)) {
            throw ApiException.conflict("VIN déjà enregistré");
        }
        VehiculeUtilisateur v = new VehiculeUtilisateur();
        v.setProprietaire(owner);
        apply(v, req, plate, vin);
        vehicleRepository.save(v);
        return DtoMapper.toVehicle(v);
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> listMine(CurrentUser cu) {
        return vehicleRepository.findByProprietaireKeycloakIdOrderByCreatedAtDesc(cu.keycloakId())
                .stream().map(DtoMapper::toVehicle).toList();
    }

    /** GET /api/my-vehicles/{id} → 200 · 404. Also called by MS3 (garage needs the client's vehicle). */
    @Transactional(readOnly = true)
    public VehicleResponse getById(Long id) {
        return DtoMapper.toVehicle(find(id));
    }

    public VehicleResponse update(CurrentUser cu, Long id, VehicleRequest req) {
        VehiculeUtilisateur v = find(id);
        checkOwner(cu, v);
        String plate = normalizePlate(req.immatriculation());
        String vin = normalizeVin(req.vin());
        vehicleRepository.findByImmatriculationIgnoreCase(plate)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> { throw ApiException.conflict("Immatriculation déjà enregistrée"); });
        if (vin != null) {
            vehicleRepository.findByVinIgnoreCase(vin)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> { throw ApiException.conflict("VIN déjà enregistré"); });
        }
        apply(v, req, plate, vin);
        return DtoMapper.toVehicle(v);
    }

    public void delete(CurrentUser cu, Long id) {
        VehiculeUtilisateur v = find(id);
        checkOwner(cu, v);
        vehicleRepository.delete(v);
    }

    // ---------- Events ----------

    /** VehicleSold (MS1): transfer the vehicle to the buyer if they have a profile, otherwise remove it. */
    public void handleVehicleSold(VehicleSoldEvent e) {
        Optional<VehiculeUtilisateur> found = Optional.empty();
        if (StringUtils.hasText(e.vin())) {
            found = vehicleRepository.findByVinIgnoreCase(e.vin().trim());
        }
        if (found.isEmpty() && StringUtils.hasText(e.immatriculation())) {
            found = vehicleRepository.findByImmatriculationIgnoreCase(normalizePlate(e.immatriculation()));
        }
        if (found.isEmpty()) {
            log.info("VehicleSold: vehicle not registered in MS5, nothing to do");
            return;
        }
        VehiculeUtilisateur v = found.get();
        if (e.sellerId() != null && !e.sellerId().equals(v.getProprietaire().getKeycloakId())) {
            log.warn("VehicleSold ignored: seller {} is not the owner of vehicle {}", e.sellerId(), v.getId());
            return;
        }
        Optional<ProfilUtilisateur> buyer = e.buyerId() == null
                ? Optional.empty()
                : profileService.findProfile(e.buyerId());
        if (buyer.isPresent()) {
            v.setProprietaire(buyer.get());
            log.info("Vehicle {} transferred to buyer {}", v.getId(), e.buyerId());
        } else {
            vehicleRepository.delete(v);
            log.info("Vehicle {} removed from seller's garage", v.getId());
        }
    }

    /** RepairCompleted (MS3): keep the highest known mileage. */
    public void handleRepairCompleted(RepairCompletedEvent e) {
        if (e.vehiculeId() == null || e.kilometrage() == null) {
            return;
        }
        vehicleRepository.findById(e.vehiculeId()).ifPresentOrElse(v -> {
            if (v.getKilometrage() == null || e.kilometrage() > v.getKilometrage()) {
                v.setKilometrage(e.kilometrage());
                log.info("Vehicle {} mileage updated to {}", v.getId(), e.kilometrage());
            }
        }, () -> log.warn("RepairCompleted: vehicle {} not found", e.vehiculeId()));
    }

    // ---------- helpers ----------

    private VehiculeUtilisateur find(Long id) {
        return vehicleRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Véhicule introuvable"));
    }

    private void checkOwner(CurrentUser cu, VehiculeUtilisateur v) {
        if (!cu.admin() && !v.getProprietaire().getKeycloakId().equals(cu.keycloakId())) {
            throw ApiException.forbidden("Ce véhicule ne vous appartient pas");
        }
    }

    private void apply(VehiculeUtilisateur v, VehicleRequest req, String plate, String vin) {
        v.setImmatriculation(plate);
        v.setVin(vin);
        v.setMarque(req.marque().trim());
        v.setModele(req.modele().trim());
        v.setAnnee(req.annee());
        v.setKilometrage(req.kilometrage());
    }

    private static String normalizePlate(String plate) {
        return plate.trim().toUpperCase().replaceAll("\\s+", " ");
    }

    private static String normalizeVin(String vin) {
        return StringUtils.hasText(vin) ? vin.trim().toUpperCase() : null;
    }
}
