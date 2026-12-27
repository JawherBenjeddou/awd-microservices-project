package com.autoworld.profiles.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.autoworld.profiles.entity.UserProfile;

public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
}
