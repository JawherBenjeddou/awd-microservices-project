package com.autoworld.vehiclerental.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.vehiclerental.entity.VerificationAgence;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;
import com.autoworld.vehiclerental.repository.VerificationAgenceRepository;

@Service
public class VerificationAgenceService {

	private final VehiculeLocationRepository vehiculeRepository;
	private final VerificationAgenceRepository verificationRepository;

	public VerificationAgenceService(VehiculeLocationRepository vehiculeRepository,
			VerificationAgenceRepository verificationRepository) {
		this.vehiculeRepository = vehiculeRepository;
		this.verificationRepository = verificationRepository;
	}

	@Transactional
	public void actualiserSiConnue(Long agenceId, boolean verifiee) {
		if (!vehiculeRepository.existsByAgenceId(agenceId)) {
			return;
		}
		VerificationAgence verification = verificationRepository.findByAgenceId(agenceId)
				.orElseGet(() -> new VerificationAgence(agenceId, verifiee));
		verification.setVerifiee(verifiee);
		verificationRepository.save(verification);
	}
}
