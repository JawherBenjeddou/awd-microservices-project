package com.autoworld.profile.dto;

import java.util.Comparator;
import java.util.List;

import com.autoworld.profile.domain.DocumentVerification;
import com.autoworld.profile.domain.HoraireOuverture;
import com.autoworld.profile.domain.ProfilProfessionnel;
import com.autoworld.profile.domain.ProfilUtilisateur;
import com.autoworld.profile.domain.Promotion;
import com.autoworld.profile.domain.VehiculeUtilisateur;

/** Entity → DTO conversions (call inside a transaction: some relations are lazy). */
public final class DtoMapper {

    private DtoMapper() {
    }

    public static ProfileResponse toProfile(ProfilUtilisateur u, Long profilProId) {
        return new ProfileResponse(u.getId(), u.getKeycloakId(), u.getNom(), u.getPrenom(), u.getEmail(),
                u.getVille(), u.getTelephone(), u.getTypeCompte(), profilProId, u.getCreatedAt());
    }

    public static VehicleResponse toVehicle(VehiculeUtilisateur v) {
        return new VehicleResponse(v.getId(), v.getProprietaire().getId(), v.getProprietaire().getKeycloakId(),
                v.getImmatriculation(), v.getVin(), v.getMarque(), v.getModele(), v.getAnnee(), v.getKilometrage());
    }

    public static DocumentResponse toDocument(DocumentVerification d) {
        return new DocumentResponse(d.getId(), d.getType(), d.getNomFichier(), d.getContentType(),
                d.getFichierUrl(), d.getDateDepot());
    }

    public static HoraireDto toHoraire(HoraireOuverture h) {
        return new HoraireDto(h.getJour(), h.getOuverture(), h.getFermeture());
    }

    public static PromotionResponse toPromotion(Promotion p) {
        return new PromotionResponse(p.getId(), p.getTitre(), p.getDescription(), p.getPourcentageRemise(),
                p.getDebut(), p.getFin(), p.isActive(), p.isEnCours());
    }

    /** Full pro card. includeDocuments = false for public views (documents are private). */
    public static ProResponse toPro(ProfilProfessionnel p, boolean includeDocuments) {
        List<DocumentResponse> docs = includeDocuments
                ? p.getDocuments().stream().map(DtoMapper::toDocument).toList()
                : List.of();
        List<HoraireDto> horaires = p.getHoraires().stream()
                .sorted(Comparator.comparing(HoraireOuverture::getJour))
                .map(DtoMapper::toHoraire)
                .toList();
        List<PromotionResponse> promos = p.getPromotions().stream().map(DtoMapper::toPromotion).toList();
        return new ProResponse(p.getId(), p.getPublicId(), p.getProprietaire().getId(), p.getRaisonSociale(), p.getType(),
                p.getDescription(), p.getAdresse(), p.getVille(), p.getTelephone(), p.getLatitude(),
                p.getLongitude(), p.getNoteMoyenne(), p.getNombreAvis(), p.getStatut(), p.getMotifDecision(),
                p.getDateDecision(), p.getCreatedAt(), docs, horaires, promos);
    }

    public static ProSummaryResponse toSummary(ProfilProfessionnel p, Double distanceKm) {
        return new ProSummaryResponse(p.getId(), p.getPublicId(), p.getRaisonSociale(), p.getType(), p.getVille(), p.getAdresse(),
                p.getTelephone(), p.getLatitude(), p.getLongitude(), p.getNoteMoyenne(), p.getNombreAvis(),
                p.getStatut(), distanceKm);
    }

    /** Card read by MS3 (garage of an appointment) and by the workshop screen. */
    public static BusinessProfileResponse toBusinessProfile(ProfilProfessionnel p) {
        String status = switch (p.getStatut()) {
            case VERIFIE -> "ACTIVE";
            case SUSPENDU -> "SUSPENDED";
            case REJETE -> "REJECTED";
            case EN_ATTENTE -> "PENDING";
        };
        return new BusinessProfileResponse(p.getPublicId(), p.getRaisonSociale(), p.getType().name(), status,
                p.isVerifie(), p.getVille());
    }

    /** Contact details are returned to the owner and to administrators only. */
    public static PublicProfileResponse toPublicProfile(ProfilUtilisateur u, boolean withContact) {
        return new PublicProfileResponse(u.getId(), u.getPrenom(), u.getNom(), withContact ? u.getEmail() : null,
                withContact ? u.getTelephone() : null, u.getVille());
    }

    public static VerifiedStatusResponse toVerified(ProfilProfessionnel p) {
        return new VerifiedStatusResponse(p.getId(), p.getProprietaire().getKeycloakId(), p.isVerifie(),
                p.getStatut(), p.getType(), p.getRaisonSociale());
    }
}
