package com.autoworld.vehiclerental.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
	/*
	 * spring.jpa.open-in-view=false : la reponse JSON est construite apres la transaction. Chaque
	 * lecture charge donc le vehicule, le contrat et les etats des lieux avec la reservation, sinon
	 * relire une reservation existante echoue (LazyInitializationException).
	 */
	@Override
	@EntityGraph(attributePaths = {"vehicule", "contrat", "etatsDesLieux"})
	Optional<Reservation> findById(Long id);

	@Override
	@EntityGraph(attributePaths = {"vehicule", "contrat", "etatsDesLieux"})
	List<Reservation> findAll();

	@EntityGraph(attributePaths = {"vehicule", "contrat", "etatsDesLieux"})
	List<Reservation> findByClientIdOrderByDateDebutDesc(String clientId);

	@EntityGraph(attributePaths = {"vehicule", "contrat", "etatsDesLieux"})
	List<Reservation> findByVehiculeAgenceIdOrderByDateDebutDesc(Long agenceId);

	@Query("""
			select (count(r) > 0) from Reservation r
			where r.vehicule.id = :vehiculeId
			and r.statut in :statuts
			and r.dateDebut < :fin and r.dateFin > :debut
			""")
	boolean existsChevauchement(@Param("vehiculeId") Long vehiculeId,
			@Param("debut") LocalDate debut, @Param("fin") LocalDate fin,
			@Param("statuts") Collection<StatutReservation> statuts);

	boolean existsByVehiculeId(Long vehiculeId);

	/** Suspension d'une agence : ses reservations non payees sont annulees. */
	@EntityGraph(attributePaths = {"vehicule"})
	List<Reservation> findByVehiculeAgenceIdAndStatut(Long agenceId, StatutReservation statut);

	/** Relance planifiee des paiements, hors transaction : le vehicule et son tarif sont charges. */
	@EntityGraph(attributePaths = {"vehicule", "vehicule.tarif"})
	List<Reservation> findByPaiementIdIsNullAndStatut(StatutReservation statut);
}
