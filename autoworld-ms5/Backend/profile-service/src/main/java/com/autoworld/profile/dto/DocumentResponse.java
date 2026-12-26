package com.autoworld.profile.dto;

import java.time.Instant;

import com.autoworld.profile.domain.TypeDocument;

public record DocumentResponse(
        Long id,
        TypeDocument type,
        String nomFichier,
        String contentType,
        String fichierUrl,
        Instant dateDepot) {
}
