package com.autoworld.vehiclerental.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
	List<Reservation> findByClientIdOrderByDateDebutDesc(String clientId);

	@Query("""
			select (count(r) > 0) from Reservation r
			where r.vehicule.id = :vehiculeId
			and r.statut in :statuts
			and r.dateDebut < :fin and r.dateFin > :debut
			""")
	boolean existsChevauchement(@Param("vehiculeId") Long vehiculeId,
			@Param("debut") LocalDate debut, @Param("fin") LocalDate fin,
			@Param("statuts") Collection<StatutReservation> statuts);

	List<Reservation> findByPaiementIdIsNullAndStatut(StatutReservation statut);
}
