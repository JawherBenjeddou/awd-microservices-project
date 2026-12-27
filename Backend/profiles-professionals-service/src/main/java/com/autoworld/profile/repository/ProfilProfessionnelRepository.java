package com.autoworld.profile.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.autoworld.profile.domain.ProfilProfessionnel;
import com.autoworld.profile.domain.StatutVerification;
import com.autoworld.profile.domain.TypePro;

public interface ProfilProfessionnelRepository extends JpaRepository<ProfilProfessionnel, Long> {

    Optional<ProfilProfessionnel> findByProprietaireKeycloakId(String keycloakId);

    Optional<ProfilProfessionnel> findByProprietaireId(Long proprietaireId);

    Optional<ProfilProfessionnel> findByPublicId(UUID publicId);

    List<ProfilProfessionnel> findByPublicIdIsNull();

    boolean existsByProprietaireId(Long proprietaireId);

    List<ProfilProfessionnel> findByStatutOrderByCreatedAtAsc(StatutVerification statut);

    /** Verified pros filtered by type and/or city ('' = no filter), best rated first. */
    @Query("""
            SELECT p FROM ProfilProfessionnel p
            WHERE p.statut = com.autoworld.profile.domain.StatutVerification.VERIFIE
              AND (:type IS NULL OR p.type = :type)
              AND (:ville = '' OR LOWER(p.ville) = LOWER(:ville))
            ORDER BY p.noteMoyenne DESC, p.raisonSociale ASC
            """)
    List<ProfilProfessionnel> search(@Param("type") TypePro type, @Param("ville") String ville);

    /**
     * PostGIS proximity search: verified pros within radiusMeters of (lat, lng), nearest first.
     * Strings use '' as "no filter" to avoid untyped NULL parameters in native SQL.
     */
    @Query(value = """
            SELECT p.* FROM profil_professionnel p
            WHERE p.statut = 'VERIFIE'
              AND p.location IS NOT NULL
              AND (:type = '' OR p.type = :type)
              AND (:ville = '' OR LOWER(p.ville) = LOWER(:ville))
              AND ST_DWithin(
                    CAST(p.location AS geography),
                    CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography),
                    :radiusMeters)
            ORDER BY ST_Distance(
                    CAST(p.location AS geography),
                    CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography))
            """, nativeQuery = true)
    List<ProfilProfessionnel> searchNearby(@Param("type") String type,
                                           @Param("ville") String ville,
                                           @Param("lat") double lat,
                                           @Param("lng") double lng,
                                           @Param("radiusMeters") double radiusMeters);
}
