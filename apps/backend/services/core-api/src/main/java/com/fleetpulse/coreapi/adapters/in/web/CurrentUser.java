package com.fleetpulse.coreapi.adapters.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

/** Keycloak subject of the request: the generated interfaces have no token parameter. Also used by the GraphQL adapter (FTW-44). */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static String subject() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String subject = authentication == null ? null : authentication.getName();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return subject;
    }
}
