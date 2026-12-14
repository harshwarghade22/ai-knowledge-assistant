package com.assistant.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** Reads the logged-in user's ID from a validated access token. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static UUID id(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
