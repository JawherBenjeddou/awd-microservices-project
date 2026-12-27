package com.autoworld.profile.service;

import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.autoworld.profile.domain.DocumentVerification;
import com.autoworld.profile.domain.HoraireOuverture;
import com.autoworld.profile.domain.ProfilProfessionnel;
import com.autoworld.profile.domain.ProfilUtilisateur;
import com.autoworld.profile.domain.Promotion;
import com.autoworld.profile.domain.StatutVerification;
import com.autoworld.profile.domain.TypeCompte;
import com.autoworld.profile.domain.TypeDocument;
import com.autoworld.profile.domain.TypePro;
import com.autoworld.profile.dto.BusinessProfileResponse;
import com.autoworld.profile.dto.DocumentResponse;
import com.autoworld.profile.dto.DtoMapper;
import com.autoworld.profile.dto.HoraireDto;
import com.autoworld.profile.dto.ProRequest;
import com.autoworld.profile.dto.ProResponse;
import com.autoworld.profile.dto.ProSummaryResponse;
import com.autoworld.profile.dto.PromotionRequest;
import com.autoworld.profile.dto.PromotionResponse;
import com.autoworld.profile.dto.VerificationRequest;
import com.autoworld.profile.dto.VerifiedStatusResponse;
import com.autoworld.profile.exception.ApiException;
import com.autoworld.profile.messaging.event.BusinessStatusChangedEvent;
import com.autoworld.profile.messaging.event.ProfessionalVerifiedEvent;
import com.autoworld.profile.messaging.event.ReviewPostedEvent;
import com.autoworld.profile.repository.DocumentVerificationRepository;
import com.autoworld.profile.repository.ProfilProfessionnelRepository;
import com.autoworld.profile.repository.PromotionRepository;
import com.autoworld.profile.security.CurrentUser;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProService {

    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
    private static final Set<String> ALLOWED_TYPES = Set.of("application/pdf", "image/jpeg", "image/png");
    private static final double DEFAULT_RADIUS_KM = 20;
    private static final double MAX_RADIUS_KM = 500;

    private final ProfilProfessionnelRepository proRepository;
    private final DocumentVerificationRepository documentRepository;
    private final PromotionRepository promotionRepository;
    private final ProfileService profileService;
    private final StorageService storageService;
    private final ApplicationEventPublisher eventPublisher;

    // ======================= Pro profile =======================

    /** POST /api/pros → 201 · 400 · 409 (one pro profile per user). Starts EN_ATTENTE. */
    public ProResponse create(CurrentUser cu, ProRequest req) {
        ProfilUtilisateur owner = profileService.requireProfileForAction(cu.keycloakId());
        if (proRepository.existsByProprietaireId(owner.getId())) {
            throw ApiException.conflict("Vous avez déjà un profil professionnel");
        }
        ProfilProfessionnel p = new ProfilProfessionnel();
        p.setProprietaire(owner);
        apply(p, req);
        p.setStatut(StatutVerification.EN_ATTENTE);
        owner.setTypeCompte(TypeCompte.PROFESSIONNEL);
        proRepository.save(p);
        return DtoMapper.toPro(p, true);
    }

    @Transactional(readOnly = true)
    public ProResponse getMine(CurrentUser cu) {
        ProfilProfessionnel p = proRepository.findByProprietaireKeycloakId(cu.keycloakId())
                .orElseThrow(() -> ApiException.notFound("Aucun profil professionnel"));
        return DtoMapper.toPro(p, true);
    }

    /** Pro card. Documents are visible only to the owner and admins. */
    @Transactional(readOnly = true)
    public ProResponse getById(Long id, CurrentUser cu) {
        ProfilProfessionnel p = find(id);
        return DtoMapper.toPro(p, isOwner(cu, p) || cu.admin());
    }

    public ProResponse update(Long id, CurrentUser cu, ProRequest req) {
        ProfilProfessionnel p = find(id);
        checkOwner(cu, p);
        apply(p, req);
        return DtoMapper.toPro(p, true);
    }

    // ======================= Documents =======================

    /** POST /api/pros/{id}/documents → 201 · 400 · 404. A rejected pro goes back to EN_ATTENTE. */
    public DocumentResponse uploadDocument(Long id, CurrentUser cu, TypeDocument type, MultipartFile file) {
        ProfilProfessionnel p = find(id);
        checkOwner(cu, p);
        if (type == null) {
            throw ApiException.badRequest("Type de document requis");
        }
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Fichier requis");
        }
        if (file.getContentType() == null || !ALLOWED_TYPES.contains(file.getContentType())) {
            throw ApiException.badRequest("Formats acceptés : PDF, JPEG, PNG");
        }
        String path = storageService.store(p.getId(), file);

        DocumentVerification d = new DocumentVerification();
        d.setProfilPro(p);
        d.setType(type);
        d.setCheminStockage(path);
        d.setNomFichier(file.getOriginalFilename());
        d.setContentType(file.getContentType());
        d.setDateDepot(Instant.now());
        documentRepository.save(d);
        d.setFichierUrl("/api/pros/" + p.getId() + "/documents/" + d.getId() + "/file");
        p.getDocuments().add(d);

        if (p.getStatut() == StatutVerification.REJETE) {
            p.setStatut(StatutVerification.EN_ATTENTE);
            p.setMotifDecision(null);
        }
        return DtoMapper.toDocument(d);
    }

    public record DocumentFile(Resource resource, String contentType, String fileName) {
    }

    @Transactional(readOnly = true)
    public DocumentFile loadDocument(Long proId, Long docId, CurrentUser cu) {
        ProfilProfessionnel p = find(proId);
        if (!isOwner(cu, p) && !cu.admin()) {
            throw ApiException.forbidden("Accès réservé au professionnel et aux administrateurs");
        }
        DocumentVerification d = documentRepository.findByIdAndProfilProId(docId, proId)
                .orElseThrow(() -> ApiException.notFound("Document introuvable"));
        return new DocumentFile(storageService.load(d.getCheminStockage()), d.getContentType(), d.getNomFichier());
    }

    // ======================= Admin verification =======================

    /** Pros waiting for a decision (oldest first). */
    @Transactional(readOnly = true)
    public List<ProResponse> pending() {
        return proRepository.findByStatutOrderByCreatedAtAsc(StatutVerification.EN_ATTENTE)
                .stream().map(p -> DtoMapper.toPro(p, true)).toList();
    }

    /** Every pro with its status: the admin suspends a verified pro or reactivates a suspended one. */
    @Transactional(readOnly = true)
    public List<ProResponse> all() {
        return proRepository.findAll(Sort.by("createdAt"))
                .stream().map(p -> DtoMapper.toPro(p, true)).toList();
    }

    /**
     * PUT /api/pros/{id}/verification (ADMIN) → 200 · 400 · 403 · 404.
     * EN_ATTENTE → VERIFIE | REJETE ; VERIFIE → SUSPENDU ; SUSPENDU → VERIFIE.
     * Publishes ProfessionalVerified (after commit) → MS1, MS2.
     */
    public ProResponse decide(Long id, VerificationRequest req) {
        ProfilProfessionnel p = find(id);
        StatutVerification from = p.getStatut();
        StatutVerification to = req.statut();

        if (!allowedTransitions(from).contains(to)) {
            throw ApiException.badRequest("Transition impossible : " + from + " → " + to);
        }
        // First verification only: a suspended pro was already verified once (reactivation)
        if (from == StatutVerification.EN_ATTENTE && to == StatutVerification.VERIFIE && p.getDocuments().isEmpty()) {
            throw ApiException.badRequest("Aucun justificatif déposé : vérification impossible");
        }
        if ((to == StatutVerification.REJETE || to == StatutVerification.SUSPENDU) && !StringUtils.hasText(req.motif())) {
            throw ApiException.badRequest("Un motif est obligatoire pour " + to);
        }
        p.setStatut(to);
        p.setMotifDecision(StringUtils.hasText(req.motif()) ? req.motif().trim() : null);
        p.setDateDecision(Instant.now());

        eventPublisher.publishEvent(new ProfessionalVerifiedEvent(
                p.getId(), p.getProprietaire().getKeycloakId(), p.getType().name(), p.getRaisonSociale(),
                to.name(), to == StatutVerification.VERIFIE, Instant.now()));
        // Same decision for MS3, in the vocabulary it expects (ACTIVE / SUSPENDED / REJECTED)
        eventPublisher.publishEvent(new BusinessStatusChangedEvent(UUID.randomUUID(), p.getPublicId(),
                p.getType().name(), DtoMapper.toBusinessProfile(p).status(), Instant.now()));
        return DtoMapper.toPro(p, true);
    }

    private static Set<StatutVerification> allowedTransitions(StatutVerification from) {
        return switch (from) {
            case EN_ATTENTE -> EnumSet.of(StatutVerification.VERIFIE, StatutVerification.REJETE);
            case VERIFIE -> EnumSet.of(StatutVerification.SUSPENDU);
            case SUSPENDU -> EnumSet.of(StatutVerification.VERIFIE);
            case REJETE -> EnumSet.noneOf(StatutVerification.class); // the pro must upload a new document
        };
    }

    /** GET /api/business-profiles/{publicId} → 200 · 404. Called by MS3 (garage of an appointment or a quote). */
    @Transactional(readOnly = true)
    public BusinessProfileResponse businessProfile(UUID publicId) {
        return proRepository.findByPublicId(publicId)
                .map(DtoMapper::toBusinessProfile)
                .orElseThrow(() -> ApiException.notFound("Professionnel introuvable"));
    }

    /** GET /api/pros/{id}/verified → 200 · 404. Called by MS2 (agency of a rental vehicle). */
    @Transactional(readOnly = true)
    public VerifiedStatusResponse verifiedStatus(Long id) {
        return DtoMapper.toVerified(find(id));
    }

    // ======================= Search =======================

    /**
     * GET /api/pros/search → 200 · 400. Verified pros only.
     * With lat + lng: PostGIS radius search (default 20 km), sorted by distance.
     */
    @Transactional(readOnly = true)
    public List<ProSummaryResponse> search(TypePro type, String ville, Double lat, Double lng, Double radiusKm) {
        String villeFilter = StringUtils.hasText(ville) ? ville.trim() : "";
        if ((lat == null) != (lng == null)) {
            throw ApiException.badRequest("lat et lng doivent être fournis ensemble");
        }
        if (lat == null) {
            return proRepository.search(type, villeFilter).stream()
                    .map(p -> DtoMapper.toSummary(p, null))
                    .toList();
        }
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw ApiException.badRequest("Coordonnées invalides");
        }
        double radius = radiusKm == null ? DEFAULT_RADIUS_KM : radiusKm;
        if (radius <= 0 || radius > MAX_RADIUS_KM) {
            throw ApiException.badRequest("Rayon entre 0 et " + (int) MAX_RADIUS_KM + " km");
        }
        String typeFilter = type == null ? "" : type.name();
        return proRepository.searchNearby(typeFilter, villeFilter, lat, lng, radius * 1000).stream()
                .map(p -> DtoMapper.toSummary(p, round(haversineKm(lat, lng, p.getLatitude(), p.getLongitude()))))
                .toList();
    }

    // ======================= Hours & promotions =======================

    /** Replaces the opening hours (0..7 days). */
    public ProResponse setHours(Long id, CurrentUser cu, List<HoraireDto> hours) {
        ProfilProfessionnel p = find(id);
        checkOwner(cu, p);
        if (hours.size() > 7) {
            throw ApiException.badRequest("7 jours maximum");
        }
        Set<java.time.DayOfWeek> days = new HashSet<>();
        for (HoraireDto h : hours) {
            if (h == null || h.jour() == null || h.ouverture() == null || h.fermeture() == null) {
                throw ApiException.badRequest("Chaque horaire doit avoir un jour, une ouverture et une fermeture");
            }
            if (!days.add(h.jour())) {
                throw ApiException.badRequest("Jour en double : " + h.jour());
            }
            if (!h.ouverture().isBefore(h.fermeture())) {
                throw ApiException.badRequest("L'ouverture doit précéder la fermeture (" + h.jour() + ")");
            }
        }
        // Delete old rows first (unique constraint pro + jour), then insert the new ones
        p.getHoraires().clear();
        proRepository.saveAndFlush(p);
        for (HoraireDto h : hours) {
            HoraireOuverture ho = new HoraireOuverture();
            ho.setProfilPro(p);
            ho.setJour(h.jour());
            ho.setOuverture(h.ouverture());
            ho.setFermeture(h.fermeture());
            p.getHoraires().add(ho);
        }
        return DtoMapper.toPro(p, true);
    }

    public PromotionResponse addPromotion(Long id, CurrentUser cu, PromotionRequest req) {
        ProfilProfessionnel p = find(id);
        checkOwner(cu, p);
        if (req.fin().isBefore(req.debut())) {
            throw ApiException.badRequest("La date de fin doit suivre la date de début");
        }
        Promotion promo = new Promotion();
        promo.setProfilPro(p);
        promo.setTitre(req.titre().trim());
        promo.setDescription(req.description());
        promo.setPourcentageRemise(req.pourcentageRemise());
        promo.setDebut(req.debut());
        promo.setFin(req.fin());
        promo.setActive(true);
        promotionRepository.save(promo);
        p.getPromotions().add(promo);
        return DtoMapper.toPromotion(promo);
    }

    /** Public list: active promotions of a verified pro. */
    @Transactional(readOnly = true)
    public List<PromotionResponse> publicPromotions(Long id) {
        ProfilProfessionnel p = find(id);
        if (!p.isVerifie()) {
            return List.of();
        }
        return promotionRepository.findByProfilProIdAndActiveTrueOrderByDebutAsc(id)
                .stream().map(DtoMapper::toPromotion).toList();
    }

    public PromotionResponse togglePromotion(Long id, Long promoId, CurrentUser cu) {
        ProfilProfessionnel p = find(id);
        checkOwner(cu, p);
        Promotion promo = promotionRepository.findByIdAndProfilProId(promoId, id)
                .orElseThrow(() -> ApiException.notFound("Promotion introuvable"));
        promo.setActive(!promo.isActive());
        return DtoMapper.toPromotion(promo);
    }

    public void deletePromotion(Long id, Long promoId, CurrentUser cu) {
        ProfilProfessionnel p = find(id);
        checkOwner(cu, p);
        Promotion promo = promotionRepository.findByIdAndProfilProId(promoId, id)
                .orElseThrow(() -> ApiException.notFound("Promotion introuvable"));
        p.getPromotions().remove(promo);
    }

    // ======================= Events =======================

    /** ReviewPosted (MS6): incremental average. */
    public void applyReview(ReviewPostedEvent e) {
        if ((e.profilProId() == null && e.garageId() == null) || e.note() == null || e.note() < 1 || e.note() > 5) {
            log.warn("ReviewPosted ignored (invalid payload): {}", e);
            return;
        }
        var pro = e.profilProId() != null
                ? proRepository.findById(e.profilProId())
                : proRepository.findByPublicId(e.garageId());
        pro.ifPresentOrElse(p -> {
            int n = p.getNombreAvis();
            double avg = (p.getNoteMoyenne() * n + e.note()) / (n + 1);
            p.setNombreAvis(n + 1);
            p.setNoteMoyenne(Math.round(avg * 100.0) / 100.0);
        }, () -> log.warn("ReviewPosted: pro {} / {} not found", e.profilProId(), e.garageId()));
    }

    // ======================= helpers =======================

    private ProfilProfessionnel find(Long id) {
        return proRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Professionnel introuvable"));
    }

    private static boolean isOwner(CurrentUser cu, ProfilProfessionnel p) {
        return cu != null && p.getProprietaire().getKeycloakId().equals(cu.keycloakId());
    }

    private static void checkOwner(CurrentUser cu, ProfilProfessionnel p) {
        if (!isOwner(cu, p)) {
            throw ApiException.forbidden("Ce profil professionnel ne vous appartient pas");
        }
    }

    private void apply(ProfilProfessionnel p, ProRequest req) {
        if ((req.latitude() == null) != (req.longitude() == null)) {
            throw ApiException.badRequest("latitude et longitude doivent être fournies ensemble");
        }
        p.setRaisonSociale(req.raisonSociale().trim());
        p.setType(req.type());
        p.setDescription(req.description());
        p.setAdresse(req.adresse());
        p.setVille(req.ville().trim());
        p.setTelephone(req.telephone());
        p.setLatitude(req.latitude());
        p.setLongitude(req.longitude());
        p.setLocation(toPoint(req.latitude(), req.longitude()));
    }

    private static Point toPoint(Double lat, Double lng) {
        if (lat == null || lng == null) {
            return null;
        }
        return GEOMETRY.createPoint(new Coordinate(lng, lat)); // x = longitude, y = latitude
    }

    private static double haversineKm(double lat1, double lng1, Double lat2, Double lng2) {
        if (lat2 == null || lng2 == null) {
            return 0;
        }
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    private static double round(double km) {
        return Math.round(km * 10.0) / 10.0;
    }
}
