package com.autoworld.profile.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.autoworld.profile.dto.VehicleRequest;
import com.autoworld.profile.dto.VehicleResponse;
import com.autoworld.profile.security.CurrentUser;
import com.autoworld.profile.service.VehicleService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/my-vehicles")
@RequiredArgsConstructor
@Tag(name = "Mes véhicules", description = "Véhicules personnels des utilisateurs")
public class VehicleController {

    private final VehicleService vehicleService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter un véhicule", description = "201, 400, 409")
    public VehicleResponse add(CurrentUser user, @Valid @RequestBody VehicleRequest request) {
        return vehicleService.add(user, request);
    }

    @GetMapping
    @Operation(summary = "Lister mes véhicules", description = "200")
    public List<VehicleResponse> listMine(CurrentUser user) {
        return vehicleService.listMine(user);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Véhicule client (appelé par MS3)", description = "200, 404")
    public VehicleResponse getById(@PathVariable Long id) {
        return vehicleService.getById(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un véhicule", description = "200, 400, 403, 404, 409")
    public VehicleResponse update(CurrentUser user, @PathVariable Long id, @Valid @RequestBody VehicleRequest request) {
        return vehicleService.update(user, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un véhicule", description = "204, 403, 404")
    public void delete(CurrentUser user, @PathVariable Long id) {
        vehicleService.delete(user, id);
    }
}
