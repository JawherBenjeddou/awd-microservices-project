package com.autoworld.profiles.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.autoworld.profiles.entity.UserProfile;
import com.autoworld.profiles.repository.UserProfileRepository;

/** Seeds three profiles so MS1 has buyers and sellers to reference (ids 1, 2, 3). */
@Component
public class DataInitializer implements CommandLineRunner {

	private final UserProfileRepository repository;

	public DataInitializer(UserProfileRepository repository) {
		this.repository = repository;
	}

	@Override
	public void run(String... args) {
		if (repository.count() > 0) {
			return;
		}
		repository.save(new UserProfile("Jawher", "Benjeddou", "jawher@autoworld.tn", "+216 20 000 001", "Tunis"));
		repository.save(new UserProfile("Sarra", "Mansour", "sarra@autoworld.tn", "+216 20 000 002", "Sousse"));
		repository.save(new UserProfile("Karim", "Trabelsi", "karim@autoworld.tn", "+216 20 000 003", "Sfax"));
	}
}
