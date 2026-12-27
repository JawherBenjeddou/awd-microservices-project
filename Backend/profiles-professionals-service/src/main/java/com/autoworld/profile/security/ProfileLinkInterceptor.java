package com.autoworld.profile.security;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.autoworld.profile.service.ProfileService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * Attaches the profile named by the "profile_id" claim of the token to the Keycloak account,
 * the first time this account calls MS5 (see ProfileService.linkPlatformProfile).
 * One database check per account, then the answer is remembered.
 */
@Component
@RequiredArgsConstructor
public class ProfileLinkInterceptor implements HandlerInterceptor {

    private final ProfileService profileService;
    private final Set<String> linked = ConcurrentHashMap.newKeySet();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            String subject = jwtAuth.getToken().getSubject();
            Object profileId = jwtAuth.getToken().getClaim("profile_id");
            if (subject != null && profileId instanceof Number id && !linked.contains(subject)) {
                profileService.linkPlatformProfile(id.longValue(), subject, jwtAuth.getToken().getClaimAsString("email"));
                linked.add(subject);
            }
        }
        return true;
    }
}
