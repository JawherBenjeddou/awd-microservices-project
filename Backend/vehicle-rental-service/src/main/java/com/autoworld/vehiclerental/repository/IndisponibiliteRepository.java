package com.autoworld.vehiclerental.repository;

import java.time.LocalDate;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.autoworld.vehiclerental.entity.Indisponibilite;

import java.util.List;

public interface IndisponibiliteRepository extends JpaRepository<Indisponibilite, Long> {
	List<Indisponibilite> findByVehiculeId(Long vehiculeId);

	@Query("""
			select (count(i) > 0) from Indisponibilite i
			where i.vehicule.id = :vehiculeId
			and i.debut < :fin and i.fin > :debut
			""")
	boolean existsChevauchement(@Param("vehiculeId") Long vehiculeId,
			@Param("debut") LocalDate debut, @Param("fin") LocalDate fin);
}
