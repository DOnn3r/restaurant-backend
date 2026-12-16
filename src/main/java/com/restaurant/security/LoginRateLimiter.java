package com.restaurant.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freine les essais répétés de mots de passe sur /api/auth/login.
 * <p>
 * Trois compteurs d'échecs, chacun sur une fenêtre de temps (15 min par défaut). Quand l'un atteint sa limite,
 * les connexions concernées reçoivent « 429 » jusqu'à la fin de la fenêtre :
 * <ul>
 *   <li>identifiant + adresse IP : 5 échecs, bloque un appareil qui devine le mot de passe d'un compte ;</li>
 *   <li>identifiant seul : 15 échecs, borne les attaques réparties sur plusieurs adresses ;</li>
 *   <li>adresse IP seule : 100 échecs, borne les essais sur de nombreux identifiants.</li>
 * </ul>
 * Compromis assumé : bloquer un identifiant quelle que soit l'adresse permet à un tiers de verrouiller un compte
 * pendant la fenêtre en multipliant les essais. C'est le prix d'une défense efficace sans service externe.
 * Les compteurs sont en mémoire : ils repartent à zéro au redémarrage du backend.
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_ENTRIES = 20_000;
    private static final int MAX_KEY_LENGTH = 100;

    private final int maxPerUserIp;
    private final int maxPerUser;
    private final int maxPerIp;
    private final Duration window;
    private final Clock clock;

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    @Autowired
    public LoginRateLimiter(@Value("${app.login-limit.per-user-ip:5}") int maxPerUserIp,
                            @Value("${app.login-limit.per-user:15}") int maxPerUser,
                            @Value("${app.login-limit.per-ip:100}") int maxPerIp,
                            @Value("${app.login-limit.window-minutes:15}") int windowMinutes) {
        this(maxPerUserIp, maxPerUser, maxPerIp, Duration.ofMinutes(windowMinutes), Clock.systemUTC());
    }

    LoginRateLimiter(int maxPerUserIp, int maxPerUser, int maxPerIp, Duration window, Clock clock) {
        this.maxPerUserIp = maxPerUserIp;
        this.maxPerUser = maxPerUser;
        this.maxPerIp = maxPerIp;
        this.window = window;
        this.clock = clock;
    }

    /** À appeler avant de vérifier le mot de passe : lève « 429 » si l'une des limites est atteinte. */
    public void checkAllowed(String username, String ip) {
        Instant now = clock.instant();
        long waitSeconds = -1; // -1 = aucun blocage en cours
        for (String key : keys(username, ip)) {
            Entry e = entries.get(key);
            if (e == null) continue;
            synchronized (e) {
                if (e.blockedUntil != null) {
                    if (now.isBefore(e.blockedUntil)) {
                        waitSeconds = Math.max(waitSeconds, Duration.between(now, e.blockedUntil).getSeconds());
                    } else {
                        e.reset();
                    }
                }
            }
        }
        if (waitSeconds >= 0) {
            long minutes = Math.max(1, (waitSeconds + 59) / 60); // arrondi à la minute supérieure
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Trop de tentatives de connexion. Réessayez dans " + minutes + " minute" + (minutes > 1 ? "s" : "") + ".");
        }
    }

    /** Enregistre un échec (identifiant inconnu, compte inactif ou mot de passe faux). */
    public void recordFailure(String username, String ip) {
        Instant now = clock.instant();
        if (entries.size() > MAX_ENTRIES) purge(now);
        String[] ks = keys(username, ip);
        int[] limits = {maxPerUserIp, maxPerUser, maxPerIp};
        for (int i = 0; i < ks.length; i++) {
            Entry e = entries.computeIfAbsent(ks[i], k -> new Entry());
            synchronized (e) {
                if (e.windowStart == null || !now.isBefore(e.windowStart.plus(window))) {
                    e.reset();
                    e.windowStart = now;
                }
                e.failures++;
                if (e.failures >= limits[i] && e.blockedUntil == null) {
                    e.blockedUntil = e.windowStart.plus(window);
                }
            }
        }
    }

    /** Une connexion réussie efface le compteur « identifiant + adresse » (pas les deux autres). */
    public void recordSuccess(String username, String ip) {
        entries.remove(keys(username, ip)[0]);
    }

    private String[] keys(String username, String ip) {
        String u = cut(username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
        String a = cut(ip == null ? "?" : ip);
        return new String[]{"ui:" + u + "|" + a, "u:" + u, "i:" + a};
    }

    private static String cut(String s) {
        return s.length() > MAX_KEY_LENGTH ? s.substring(0, MAX_KEY_LENGTH) : s;
    }

    /** Évite qu'un flot d'identifiants inventés ne fasse grossir la mémoire sans limite. */
    private void purge(Instant now) {
        entries.entrySet().removeIf(en -> {
            Entry e = en.getValue();
            synchronized (e) {
                boolean blockOver = e.blockedUntil != null && !now.isBefore(e.blockedUntil);
                boolean windowOver = e.windowStart == null || !now.isBefore(e.windowStart.plus(window));
                return e.blockedUntil == null ? windowOver : blockOver;
            }
        });
    }

    private static final class Entry {
        int failures;
        Instant windowStart;
        Instant blockedUntil;

        void reset() {
            failures = 0;
            windowStart = null;
            blockedUntil = null;
        }
    }
}
