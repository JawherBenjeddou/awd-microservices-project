package com.autoworld.vehiclerental.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.vehiclerental.entity.VerificationAgence;

public interface VerificationAgenceRepository extends JpaRepository<VerificationAgence, Long> {
	Optional<VerificationAgence> findByAgenceId(Long agenceId);
}
