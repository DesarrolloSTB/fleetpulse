package com.fleetpulse.coreapi.domain.account;

/**
 * A created checkout session (FTW-77): where the admin pays and the session id the account
 * remembers, so only one open signup checkout exists per account (review 7).
 */
public record Checkout(String url, String sessionId) {
}