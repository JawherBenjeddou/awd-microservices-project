package com.autoworld.profile.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.profile.domain.DocumentVerification;

public interface DocumentVerificationRepository extends JpaRepository<DocumentVerification, Long> {

    Optional<DocumentVerification> findByIdAndProfilProId(Long id, Long profilProId);
}
