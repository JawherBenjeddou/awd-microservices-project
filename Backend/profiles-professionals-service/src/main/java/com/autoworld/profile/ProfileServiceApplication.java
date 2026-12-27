package com.autoworld.profile;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * MS5 · Profils & professionnels.
 * Identity lives in Keycloak; the business profile (user, vehicles, verified pros) lives here.
 */
@SpringBootApplication
public class ProfileServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProfileServiceApplication.class, args);
    }
}
