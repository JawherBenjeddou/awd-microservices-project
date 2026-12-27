package com.autoworld.profile.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.autoworld.profile.dto.BusinessProfileResponse;
import com.autoworld.profile.service.ProService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Contract used by MS3 (OpenFeign) and by the workshop screen: the card of a pro by public id. */
@RestController
@RequestMapping("/api/business-profiles")
@RequiredArgsConstructor
@Tag(name = "Intégration", description = "Fiche d'un professionnel pour les autres microservices")
public class BusinessProfileController {

    private final ProService proService;

    @GetMapping("/{id}")
    @Operation(summary = "Fiche d'un pro par identifiant public (MS3)",
               description = "200, 404 · public · status = ACTIVE, PENDING, REJECTED ou SUSPENDED")
    public BusinessProfileResponse byPublicId(@PathVariable UUID id) {
        return proService.businessProfile(id);
    }
}
