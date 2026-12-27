package com.autoworld.profiles.controller;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class BusinessProfileController {
    private final JdbcTemplate db;

    public BusinessProfileController(JdbcTemplate db) {
        this.db = db;
    }

    @GetMapping("/api/business-profiles/{id}")
    public Map<String, Object> garage(@PathVariable UUID id) {
        return db.queryForList("select * from business_profiles where id = ?", id.toString()).stream()
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/api/pros/{id}/verified")
    public boolean verified(@PathVariable Long id) {
        return Boolean.TRUE.equals(db.queryForObject(
                "select count(*) > 0 from business_profiles where owner_id = ? and verified and status = 'ACTIVE'",
                Boolean.class, id));
    }
}
