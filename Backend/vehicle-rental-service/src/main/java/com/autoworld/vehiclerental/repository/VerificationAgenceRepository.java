package com.autoworld.vehiclerental.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.vehiclerental.entity.VerificationAgence;

public interface VerificationAgenceRepository extends JpaRepository<VerificationAgence, Long> {
	Optional<VerificationAgence> findByAgenceId(Long agenceId);

	/** Agences que MS5 a suspendues ou rejetees. */
	List<VerificationAgence> findByVerifieeFalse();
}
