package com.autoworld.profile.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.autoworld.profile.dto.CreateProfileRequest;
import com.autoworld.profile.dto.ProfileResponse;
import com.autoworld.profile.dto.PublicProfileResponse;
import com.autoworld.profile.dto.UpdateProfileRequest;
import com.autoworld.profile.security.CurrentUser;
import com.autoworld.profile.service.ProfileService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/profiles")
@RequiredArgsConstructor
@Tag(name = "Profils", description = "Profil métier de l'utilisateur connecté")
public class ProfileController {

    private final ProfileService profileService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer son profil", description = "201, 400, 409")
    public ProfileResponse create(CurrentUser user, @Valid @RequestBody CreateProfileRequest request) {
        return profileService.create(user, request);
    }

    @GetMapping("/me")
    @Operation(summary = "Mon profil", description = "200, 401, 404 si le profil n'est pas encore créé")
    public ProfileResponse me(CurrentUser user) {
        return profileService.me(user);
    }

    // ---------- Read by the other services (OpenFeign) ----------

    @GetMapping("/{id}")
    @Operation(summary = "Profil d'un utilisateur (MS1)",
               description = "200, 404 · email et téléphone réservés au titulaire et aux administrateurs")
    public PublicProfileResponse byId(CurrentUser user, @PathVariable Long id) {
        return profileService.publicProfile(id, user);
    }

    @GetMapping("/{id}/pro-verified")
    @Operation(summary = "Cet utilisateur est-il un professionnel vérifié ? (MS1)", description = "200 · public")
    public boolean proVerified(@PathVariable Long id) {
        return profileService.isVerifiedPro(id);
    }

    @PutMapping("/me")
    @Operation(summary = "Modifier mon profil", description = "200, 400, 404")
    public ProfileResponse updateMe(CurrentUser user, @Valid @RequestBody UpdateProfileRequest request) {
        return profileService.updateMe(user, request);
    }
}
