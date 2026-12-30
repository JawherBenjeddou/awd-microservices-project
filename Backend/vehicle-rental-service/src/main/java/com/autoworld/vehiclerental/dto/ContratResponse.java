package com.autoworld.vehiclerental.dto;

import java.time.LocalDateTime;

public record ContratResponse(String numero, LocalDateTime dateSignature, String conditions, boolean signe) {
}
