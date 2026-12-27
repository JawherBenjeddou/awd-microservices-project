package tn.esprit.autoworld.vehiclesales.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;

public interface AnnonceVenteRepository extends JpaRepository<AnnonceVente, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from AnnonceVente a where a.id = ?1")
    java.util.Optional<AnnonceVente> lockById(Long id);
}
