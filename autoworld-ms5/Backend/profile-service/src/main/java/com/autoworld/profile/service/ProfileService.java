package com.autoworld.profile.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.autoworld.profile.domain.ProfilProfessionnel;
import com.autoworld.profile.domain.ProfilUtilisateur;
import com.autoworld.profile.domain.TypeCompte;
import com.autoworld.profile.dto.CreateProfileRequest;
import com.autoworld.profile.dto.DtoMapper;
import com.autoworld.profile.dto.ProfileResponse;
import com.autoworld.profile.dto.UpdateProfileRequest;
import com.autoworld.profile.exception.ApiException;
import com.autoworld.profile.repository.ProfilProfessionnelRepository;
import com.autoworld.profile.repository.ProfilUtilisateurRepository;
import com.autoworld.profile.security.CurrentUser;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class ProfileService {

    private final ProfilUtilisateurRepository userRepository;
    private final ProfilProfessionnelRepository proRepository;

    /** POST /api/profiles → 201 · 400 · 409 (one profile per Keycloak account). */
    public ProfileResponse create(CurrentUser cu, CreateProfileRequest req) {
        if (userRepository.existsByKeycloakId(cu.keycloakId())) {
            throw ApiException.conflict("Un profil existe déjà pour ce compte");
        }
        String email = StringUtils.hasText(req.email()) ? req.email().trim() : cu.email();
        if (!StringUtils.hasText(email)) {
            throw ApiException.badRequest("Email requis");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Cet email est déjà utilisé par un autre profil");
        }
        ProfilUtilisateur u = new ProfilUtilisateur();
        u.setKeycloakId(cu.keycloakId());
        u.setNom(req.nom().trim());
        u.setPrenom(req.prenom().trim());
        u.setEmail(email.toLowerCase());
        u.setVille(req.ville());
        u.setTelephone(req.telephone());
        u.setTypeCompte(req.typeCompte() != null ? req.typeCompte() : TypeCompte.PARTICULIER);
        userRepository.save(u);
        return DtoMapper.toProfile(u, null);
    }

    /** GET /api/profiles/me → 200 · 404 when the profile has not been created yet. */
    @Transactional(readOnly = true)
    public ProfileResponse me(CurrentUser cu) {
        ProfilUtilisateur u = requireProfile(cu.keycloakId());
        Long proId = proRepository.findByProprietaireKeycloakId(cu.keycloakId())
                .map(ProfilProfessionnel::getId)
                .orElse(null);
        return DtoMapper.toProfile(u, proId);
    }

    public ProfileResponse updateMe(CurrentUser cu, UpdateProfileRequest req) {
        ProfilUtilisateur u = requireProfile(cu.keycloakId());
        u.setNom(req.nom().trim());
        u.setPrenom(req.prenom().trim());
        u.setVille(req.ville());
        u.setTelephone(req.telephone());
        Long proId = proRepository.findByProprietaireKeycloakId(cu.keycloakId())
                .map(ProfilProfessionnel::getId)
                .orElse(null);
        return DtoMapper.toProfile(u, proId);
    }

    @Transactional(readOnly = true)
    public Optional<ProfilUtilisateur> findProfile(String keycloakId) {
        return userRepository.findByKeycloakId(keycloakId);
    }

    @Transactional(readOnly = true)
    public ProfilUtilisateur requireProfile(String keycloakId) {
        return userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> ApiException.notFound("Profil introuvable : créez d'abord votre profil"));
    }

    /** For actions that need a profile (add vehicle, create pro): missing profile = 400. */
    @Transactional(readOnly = true)
    public ProfilUtilisateur requireProfileForAction(String keycloakId) {
        return userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> ApiException.badRequest("Créez d'abord votre profil utilisateur"));
    }
}
