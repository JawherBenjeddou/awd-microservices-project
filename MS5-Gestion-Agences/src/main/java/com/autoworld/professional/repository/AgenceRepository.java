package com.autoworld.professional.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.professional.entity.Agence;

public interface AgenceRepository extends JpaRepository<Agence, Long> {

	boolean existsByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
}
