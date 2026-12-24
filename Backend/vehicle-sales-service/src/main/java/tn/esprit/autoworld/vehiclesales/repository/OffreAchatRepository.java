package tn.esprit.autoworld.vehiclesales.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.entity.StatutOffre;

public interface OffreAchatRepository extends JpaRepository<OffreAchat, Long> {

	List<OffreAchat> findByAnnonceIdOrderByDateOffreDesc(Long annonceId);

	Optional<OffreAchat> findByIdAndAnnonceId(Long id, Long annonceId);

	List<OffreAchat> findByAnnonceIdAndStatut(Long annonceId, StatutOffre statut);

	Optional<OffreAchat> findFirstByAnnonceIdAndStatut(Long annonceId, StatutOffre statut);

	List<OffreAchat> findByAnnonceIdAndAcheteurIdAndStatut(Long annonceId, Long acheteurId, StatutOffre statut);
}
