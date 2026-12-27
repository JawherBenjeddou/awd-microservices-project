package com.autoworld.profiles.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.autoworld.profiles.entity.UserProfile;
import com.autoworld.profiles.repository.UserProfileRepository;

import jakarta.validation.Valid;

/** Provider side of the OpenFeign communication: MS1 calls GET /api/profiles/{id}. */
@RestController
@RequestMapping("/api/profiles")
public class UserProfileController {

	private final UserProfileRepository repository;

	public UserProfileController(UserProfileRepository repository) {
		this.repository = repository;
	}

	@GetMapping
	public List<UserProfile> findAll() {
		return repository.findAll();
	}

	/** 404 when the id is unknown: MS1 receives it as FeignException.NotFound. */
	@GetMapping("/{id}")
	public UserProfile findById(@PathVariable Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile " + id + " not found"));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public UserProfile create(@Valid @RequestBody UserProfile profile) {
		profile.setId(null);
		return repository.save(profile);
	}
}
