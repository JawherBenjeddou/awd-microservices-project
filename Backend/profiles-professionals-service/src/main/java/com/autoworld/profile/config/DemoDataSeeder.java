package com.autoworld.profile.config;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.profile.domain.HoraireOuverture;
import com.autoworld.profile.domain.ProfilProfessionnel;
import com.autoworld.profile.domain.ProfilUtilisateur;
import com.autoworld.profile.domain.Promotion;
import com.autoworld.profile.domain.StatutVerification;
import com.autoworld.profile.domain.TypeCompte;
import com.autoworld.profile.domain.TypePro;
import com.autoworld.profile.domain.VehiculeUtilisateur;
import com.autoworld.profile.repository.ProfilProfessionnelRepository;
import com.autoworld.profile.repository.ProfilUtilisateurRepository;
import com.autoworld.profile.repository.VehiculeUtilisateurRepository;
import com.autoworld.profile.service.ProfileService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Demo data of the AutoWorld platform, created once on an empty database.
 * <ul>
 *   <li>Profiles 1 (account "admin") and 2 (account "user"): the ids carried by the "profile_id"
 *       claim of the Keycloak realm, used by MS1 as seller / buyer ids.</li>
 *   <li>Two verified garages whose public ids are the garage ids of the MS3 demo services.</li>
 *   <li>One verified rental agency for MS2.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    public static final UUID ATELIER_ATLAS = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    public static final UUID GARAGE_DU_PORT = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000002");
    public static final UUID AUTOLOC_TUNIS = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000003");

    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);

    private final ProfilUtilisateurRepository userRepository;
    private final ProfilProfessionnelRepository proRepository;
    private final VehiculeUtilisateurRepository vehicleRepository;

    @Value("${autoworld.demo-data:true}")
    private boolean enabled;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Pros created before the public id existed
        proRepository.findByPublicIdIsNull().forEach(p -> p.setPublicId(UUID.randomUUID()));
        if (!enabled || userRepository.count() > 0) {
            return;
        }
        ProfilUtilisateur admin = user("AutoWorld", "Admin", "admin@autoworld.tn", "Tunis", "+216 71 000 001",
                TypeCompte.PROFESSIONNEL);
        ProfilUtilisateur client = user("AutoWorld", "Utilisateur", "user@autoworld.tn", "Tunis", "+216 71 000 002",
                TypeCompte.PARTICULIER);
        ProfilUtilisateur portOwner = user("Ben Salah", "Karim", "garage.port@autoworld.tn", "Sousse",
                "+216 73 000 003", TypeCompte.PROFESSIONNEL);
        ProfilUtilisateur agencyOwner = user("Trabelsi", "Sonia", "autoloc@autoworld.tn", "Tunis",
                "+216 71 000 004", TypeCompte.PROFESSIONNEL);

        ProfilProfessionnel atlas = pro(ATELIER_ATLAS, admin, "Atelier Atlas", TypePro.GARAGE,
                "Entretien, freinage et diagnostic toutes marques", "12 rue de l'Atlas", "Tunis",
                "+216 71 100 100", 36.8065, 10.1815);
        pro(GARAGE_DU_PORT, portOwner, "Garage du Port", TypePro.GARAGE,
                "Mécanique générale et carrosserie", "Avenue du Port", "Sousse", "+216 73 200 200",
                35.8256, 10.6369);
        pro(AUTOLOC_TUNIS, agencyOwner, "AutoLoc Tunis", TypePro.AGENCE_LOCATION,
                "Location courte et longue durée, livraison à l'aéroport", "Les Berges du Lac", "Tunis",
                "+216 71 300 300", 36.8380, 10.2417);

        Promotion promo = new Promotion();
        promo.setProfilPro(atlas);
        promo.setTitre("-15 % sur la vidange");
        promo.setDescription("Huile et filtre inclus, sur rendez-vous");
        promo.setPourcentageRemise(15);
        promo.setDebut(LocalDate.now());
        promo.setFin(LocalDate.now().plusMonths(2));
        atlas.getPromotions().add(promo);

        VehiculeUtilisateur car = new VehiculeUtilisateur();
        car.setProprietaire(client);
        car.setImmatriculation("215 TU 4821");
        car.setMarque("Peugeot");
        car.setModele("208");
        car.setAnnee(2021);
        car.setKilometrage(48000);
        vehicleRepository.save(car);

        log.info("Demo data created: profiles {} and {}, 3 verified professionals", admin.getId(), client.getId());
    }

    private ProfilUtilisateur user(String nom, String prenom, String email, String ville, String telephone,
                                   TypeCompte type) {
        ProfilUtilisateur u = new ProfilUtilisateur();
        u.setNom(nom);
        u.setPrenom(prenom);
        u.setEmail(email);
        u.setVille(ville);
        u.setTelephone(telephone);
        u.setTypeCompte(type);
        // The real Keycloak id replaces this placeholder at the account's first call (profile_id claim)
        u.setKeycloakId(ProfileService.SEED_PREFIX + email);
        return userRepository.save(u);
    }

    private ProfilProfessionnel pro(UUID publicId, ProfilUtilisateur owner, String name, TypePro type,
                                    String description, String adresse, String ville, String telephone,
                                    double latitude, double longitude) {
        ProfilProfessionnel p = new ProfilProfessionnel();
        p.setPublicId(publicId);
        p.setProprietaire(owner);
        p.setRaisonSociale(name);
        p.setType(type);
        p.setDescription(description);
        p.setAdresse(adresse);
        p.setVille(ville);
        p.setTelephone(telephone);
        p.setLatitude(latitude);
        p.setLongitude(longitude);
        p.setLocation(GEOMETRY.createPoint(new Coordinate(longitude, latitude))); // x = longitude, y = latitude
        p.setStatut(StatutVerification.VERIFIE);
        for (DayOfWeek day : DayOfWeek.values()) {
            if (day == DayOfWeek.SUNDAY) {
                continue;
            }
            HoraireOuverture h = new HoraireOuverture();
            h.setProfilPro(p);
            h.setJour(day);
            h.setOuverture(LocalTime.of(8, 0));
            h.setFermeture(day == DayOfWeek.SATURDAY ? LocalTime.of(13, 0) : LocalTime.of(18, 0));
            p.getHoraires().add(h);
        }
        return proRepository.save(p);
    }
}
