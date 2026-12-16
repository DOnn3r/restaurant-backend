package com.restaurant.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class LoginRateLimiterTest {

    /** Horloge réglable pour avancer dans le temps sans attendre. */
    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-16T08:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginRateLimiter limiter = new LoginRateLimiter(5, 15, 100, Duration.ofMinutes(15), clock);

    private void fail(String user, String ip, int times) {
        for (int i = 0; i < times; i++) {
            limiter.checkAllowed(user, ip);
            limiter.recordFailure(user, ip);
        }
    }

    @Test
    void blocksAfterFiveFailuresForSameUserAndIp() {
        fail("admin", "1.1.1.1", 5);
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> limiter.checkAllowed("admin", "1.1.1.1"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatusCode());
        assertTrue(e.getReason().contains("15 minutes"));
    }

    @Test
    void otherIpIsNotBlockedByUserIpCounter() {
        fail("admin", "1.1.1.1", 5);
        assertDoesNotThrow(() -> limiter.checkAllowed("admin", "2.2.2.2"));
    }

    @Test
    void usernameIsBlockedAcrossAddressesAfterFifteenFailures() {
        for (int i = 0; i < 15; i++) {
            String ip = "10.0.0." + i;
            limiter.checkAllowed("admin", ip);
            limiter.recordFailure("admin", ip);
        }
        assertThrows(ResponseStatusException.class, () -> limiter.checkAllowed("admin", "9.9.9.9"));
    }

    @Test
    void usernameCaseAndSpacesAreNormalised() {
        fail("Admin", "1.1.1.1", 5);
        assertThrows(ResponseStatusException.class, () -> limiter.checkAllowed(" admin ", "1.1.1.1"));
    }

    @Test
    void blockLiftsAfterWindow() {
        fail("admin", "1.1.1.1", 5);
        clock.advance(Duration.ofMinutes(15));
        assertDoesNotThrow(() -> limiter.checkAllowed("admin", "1.1.1.1"));
        // et le compteur est reparti de zéro
        fail("admin", "1.1.1.1", 4);
        assertDoesNotThrow(() -> limiter.checkAllowed("admin", "1.1.1.1"));
    }

    @Test
    void failuresOutsideTheWindowDoNotAccumulate() {
        fail("admin", "1.1.1.1", 4);
        clock.advance(Duration.ofMinutes(16));
        fail("admin", "1.1.1.1", 4);
        assertDoesNotThrow(() -> limiter.checkAllowed("admin", "1.1.1.1"));
    }

    @Test
    void successResetsUserIpCounter() {
        fail("admin", "1.1.1.1", 4);
        limiter.recordSuccess("admin", "1.1.1.1");
        fail("admin", "1.1.1.1", 4);
        assertDoesNotThrow(() -> limiter.checkAllowed("admin", "1.1.1.1"));
    }

    @Test
    void ipIsBlockedAfterHundredFailuresOnManyUsernames() {
        for (int i = 0; i < 100; i++) {
            limiter.recordFailure("user" + i, "3.3.3.3");
        }
        assertThrows(ResponseStatusException.class, () -> limiter.checkAllowed("someone-else", "3.3.3.3"));
        assertDoesNotThrow(() -> limiter.checkAllowed("someone-else", "4.4.4.4"));
    }
}
