package com.autoworld.profile.web;

import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.autoworld.profile.domain.TypeDocument;
import com.autoworld.profile.domain.TypePro;
import com.autoworld.profile.dto.DocumentResponse;
import com.autoworld.profile.dto.HoraireDto;
import com.autoworld.profile.dto.ProRequest;
import com.autoworld.profile.dto.ProResponse;
import com.autoworld.profile.dto.ProSummaryResponse;
import com.autoworld.profile.dto.PromotionRequest;
import com.autoworld.profile.dto.PromotionResponse;
import com.autoworld.profile.dto.VerificationRequest;
import com.autoworld.profile.dto.VerifiedStatusResponse;
import com.autoworld.profile.security.CurrentUser;
import com.autoworld.profile.service.ProService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/pros")
@RequiredArgsConstructor
@Tag(name = "Professionnels", description = "Profils pros, vérification, recherche, horaires, promotions")
public class ProController {

    private final ProService proService;

    // ---------- Slide 15 endpoints ----------

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un profil pro", description = "201, 400, 409")
    public ProResponse create(CurrentUser user, @Valid @RequestBody ProRequest request) {
        return proService.create(user, request);
    }

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Déposer un justificatif", description = "201, 400, 403, 404 · PDF/JPEG/PNG, 10 Mo max")
    public DocumentResponse uploadDocument(CurrentUser user,
                                           @PathVariable Long id,
                                           @RequestParam("type") TypeDocument type,
                                           @RequestPart("file") MultipartFile file) {
        return proService.uploadDocument(id, user, type, file);
    }

    @PutMapping("/{id}/verification")
    @Operation(summary = "Vérifier un pro (admin)", description = "200, 400, 403, 404 · publie ProfessionalVerified")
    public ProResponse decide(@PathVariable Long id, @Valid @RequestBody VerificationRequest request) {
        return proService.decide(id, request);
    }

    @GetMapping("/search")
    @Operation(summary = "Pros par type, ville, proximité",
               description = "200, 400 · public · lat+lng ⇒ recherche PostGIS dans un rayon (radiusKm, défaut 20)")
    public List<ProSummaryResponse> search(@RequestParam(required = false) TypePro type,
                                           @RequestParam(required = false) String ville,
                                           @RequestParam(required = false) Double lat,
                                           @RequestParam(required = false) Double lng,
                                           @RequestParam(required = false) Double radiusKm) {
        return proService.search(type, ville, lat, lng, radiusKm);
    }

    @GetMapping("/{id}/verified")
    @Operation(summary = "Statut vérifié (MS1, MS2)", description = "200, 404 · public")
    public VerifiedStatusResponse verified(@PathVariable Long id) {
        return proService.verifiedStatus(id);
    }

    // ---------- Complementary endpoints (frontend) ----------

    @GetMapping("/me")
    @Operation(summary = "Mon profil pro", description = "200, 404")
    public ProResponse mine(CurrentUser user) {
        return proService.getMine(user);
    }

    @GetMapping("/pending")
    @Operation(summary = "Pros en attente de vérification (admin)", description = "200, 403")
    public List<ProResponse> pending() {
        return proService.pending();
    }

    @GetMapping("/all")
    @Operation(summary = "Tous les pros, quel que soit leur statut (admin)", description = "200, 403")
    public List<ProResponse> all() {
        return proService.all();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Fiche d'un pro", description = "200, 404 · documents visibles par le pro et l'admin")
    public ProResponse getById(CurrentUser user, @PathVariable Long id) {
        return proService.getById(id, user);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier mon profil pro", description = "200, 400, 403, 404")
    public ProResponse update(CurrentUser user, @PathVariable Long id, @Valid @RequestBody ProRequest request) {
        return proService.update(id, user, request);
    }

    @GetMapping("/{id}/documents/{docId}/file")
    @Operation(summary = "Télécharger un justificatif", description = "200, 403, 404 · pro propriétaire ou admin")
    public ResponseEntity<Resource> downloadDocument(CurrentUser user, @PathVariable Long id, @PathVariable Long docId) {
        ProService.DocumentFile file = proService.loadDocument(id, docId, user);
        MediaType type = file.contentType() != null
                ? MediaType.parseMediaType(file.contentType())
                : MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(file.fileName() != null ? file.fileName() : "document").build().toString())
                .body(file.resource());
    }

    @PutMapping("/{id}/hours")
    @Operation(summary = "Définir les horaires d'ouverture", description = "200, 400, 403, 404")
    public ProResponse setHours(CurrentUser user, @PathVariable Long id, @Valid @RequestBody List<@Valid HoraireDto> hours) {
        return proService.setHours(id, user, hours);
    }

    @PostMapping("/{id}/promotions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Publier une promotion", description = "201, 400, 403, 404")
    public PromotionResponse addPromotion(CurrentUser user, @PathVariable Long id, @Valid @RequestBody PromotionRequest request) {
        return proService.addPromotion(id, user, request);
    }

    @GetMapping("/{id}/promotions")
    @Operation(summary = "Promotions actives d'un pro vérifié", description = "200, 404 · public")
    public List<PromotionResponse> promotions(@PathVariable Long id) {
        return proService.publicPromotions(id);
    }

    @PatchMapping("/{id}/promotions/{promoId}/toggle")
    @Operation(summary = "Activer / désactiver une promotion", description = "200, 403, 404")
    public PromotionResponse togglePromotion(CurrentUser user, @PathVariable Long id, @PathVariable Long promoId) {
        return proService.togglePromotion(id, promoId, user);
    }

    @DeleteMapping("/{id}/promotions/{promoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une promotion", description = "204, 403, 404")
    public void deletePromotion(CurrentUser user, @PathVariable Long id, @PathVariable Long promoId) {
        proService.deletePromotion(id, promoId, user);
    }
}
