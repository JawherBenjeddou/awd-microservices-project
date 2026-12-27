package com.autoworld.profile.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.profile.domain.Promotion;

public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    Optional<Promotion> findByIdAndProfilProId(Long id, Long profilProId);

    List<Promotion> findByProfilProIdAndActiveTrueOrderByDebutAsc(Long profilProId);
}
