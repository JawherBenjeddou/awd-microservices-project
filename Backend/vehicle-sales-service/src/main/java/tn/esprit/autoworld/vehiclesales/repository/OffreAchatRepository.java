package tn.esprit.autoworld.vehiclesales.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.entity.StatutOffre;

public interface OffreAchatRepository extends JpaRepository<OffreAchat, Long> {

	List<OffreAchat> findByAnnonce_IdOrderByDateOffreDesc(Long annonceId);

	Optional<OffreAchat> findByIdAndAnnonce_Id(Long id, Long annonceId);

	List<OffreAchat> findByAnnonce_IdAndStatut(Long annonceId, StatutOffre statut);

	Optional<OffreAchat> findFirstByAnnonce_IdAndStatut(Long annonceId, StatutOffre statut);

	List<OffreAchat> findByAnnonce_IdAndAcheteurIdAndStatut(Long annonceId, Long acheteurId, StatutOffre statut);
}
