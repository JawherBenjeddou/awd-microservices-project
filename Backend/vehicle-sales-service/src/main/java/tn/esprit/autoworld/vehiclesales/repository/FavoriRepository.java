package tn.esprit.autoworld.vehiclesales.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.esprit.autoworld.vehiclesales.entity.Favori;

public interface FavoriRepository extends JpaRepository<Favori, Long> {
    java.util.List<Favori> findByUserId(Long userId);
    java.util.Optional<Favori> findByUserIdAndAnnonceId(Long userId, Long annonceId);
}
