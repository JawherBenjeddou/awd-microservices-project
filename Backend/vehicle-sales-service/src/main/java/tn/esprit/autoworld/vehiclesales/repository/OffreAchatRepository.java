package tn.esprit.autoworld.vehiclesales.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;

public interface OffreAchatRepository extends JpaRepository<OffreAchat, Long> {

	boolean existsByAcheteurIdAndAnnonce_Id(Long acheteurId, Long annonceId);

	List<OffreAchat> findByAcheteurId(Long acheteurId);

	List<OffreAchat> findByAnnonce_Id(Long annonceId);

	List<OffreAchat> findByAcheteurIdAndAnnonce_Id(Long acheteurId, Long annonceId);
}
