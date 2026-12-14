package com.fleetpulse.coreapi.domain.user;

import java.security.SecureRandom;

/**
 * Random first password of a new user. It follows the realm policy (upper case, lower case,
 * digit, at least 8 characters) and Keycloak asks for a new one at the first login (US-02 #4).
 */
public final class TemporaryPassword {
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String ALL = UPPER + LOWER + DIGITS;
    private static final int LENGTH = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private TemporaryPassword() {
    }

    public static String generate() {
        StringBuilder password = new StringBuilder()
                .append(pick(UPPER)).append(pick(LOWER)).append(pick(DIGITS));
        while (password.length() < LENGTH) {
            password.append(pick(ALL));
        }
        return password.toString();
    }

    private static char pick(String characters) {
        return characters.charAt(RANDOM.nextInt(characters.length()));
    }
}
