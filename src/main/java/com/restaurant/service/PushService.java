package com.restaurant.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;

/** Web Push sans contenu (VAPID) : le service worker affiche le message. */
@Service
@RequiredArgsConstructor
public class PushService {
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private final JdbcTemplate jdbc;
    private final HttpClient http = HttpClient.newHttpClient();

    public synchronized String publicKey() {
        var found = jdbc.queryForList("SELECT public_key FROM push_keys WHERE id = 1", String.class);
        if (!found.isEmpty()) return found.get(0);
        try {
            var gen = KeyPairGenerator.getInstance("EC");
            gen.initialize(new ECGenParameterSpec("secp256r1"));
            var pair = gen.generateKeyPair();
            var point = ((ECPublicKey) pair.getPublic()).getW();
            var raw = new byte[65];
            raw[0] = 4;
            copy(point.getAffineX(), raw, 1);
            copy(point.getAffineY(), raw, 33);
            var pub = B64.encodeToString(raw);
            jdbc.update("INSERT INTO push_keys VALUES (1, ?, ?)", pub,
                    B64.encodeToString(pair.getPrivate().getEncoded()));
            return pub;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void copy(BigInteger n, byte[] out, int at) {
        var b = n.toByteArray();
        int len = Math.min(b.length, 32);
        System.arraycopy(b, b.length - len, out, at + 32 - len, len);
    }

    public void subscribe(String endpoint, String username) {
        var host = URI.create(endpoint).getHost();
        // Liste fermée : empêche le serveur d'appeler une adresse arbitraire.
        if (!endpoint.startsWith("https://") || host == null || !host.matches(
                "fcm\\.googleapis\\.com|.*\\.push\\.apple\\.com|.*\\.push\\.services\\.mozilla\\.com|.*\\.notify\\.windows\\.com"))
            throw new IllegalArgumentException("Service push non reconnu");
        jdbc.update("INSERT INTO push_subscriptions VALUES (?, ?) ON CONFLICT (endpoint) DO UPDATE SET username = EXCLUDED.username",
                endpoint, username);
    }

    /** Une seule notification par transaction, envoyée après l'enregistrement de la commande. */
    public void notifyKitchenAfterCommit() {
        if (TransactionSynchronizationManager.getSynchronizations().stream().anyMatch(s -> s instanceof Send)) return;
        TransactionSynchronizationManager.registerSynchronization(new Send());
    }

    private class Send implements TransactionSynchronization {
        @Override
        public void afterCommit() {
            CompletableFuture.runAsync(PushService.this::sendToKitchen);
        }
    }

    private void sendToKitchen() {
        var key = publicKey();
        var endpoints = jdbc.queryForList("""
                SELECT s.endpoint FROM push_subscriptions s JOIN app_users u ON u.username = s.username
                WHERE u.active AND u.role IN ('CUISINIER', 'SERVEUR_CUISINIER', 'ADMIN')""", String.class);
        for (var endpoint : endpoints) {
            try {
                var req = HttpRequest.newBuilder(URI.create(endpoint))
                        .header("TTL", "600").header("Urgency", "high")
                        .header("Authorization", "vapid t=" + jwt(URI.create(endpoint)) + ", k=" + key)
                        .POST(HttpRequest.BodyPublishers.noBody()).build();
                int status = http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
                if (status == 404 || status == 410)
                    jdbc.update("DELETE FROM push_subscriptions WHERE endpoint = ?", endpoint);
                else if (status >= 300) System.err.println("Push refusé : " + status);
            } catch (Exception e) {
                System.err.println("Push impossible : " + e.getMessage());
            }
        }
    }

    private String jwt(URI endpoint) throws GeneralSecurityException {
        var claims = "{\"aud\":\"https://" + endpoint.getHost() + "\",\"exp\":" + (Instant.now().getEpochSecond() + 3600)
                + ",\"sub\":\"https://odelice.tail388a79.ts.net\"}";
        var data = B64.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8))
                + "." + B64.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        var stored = jdbc.queryForObject("SELECT private_key FROM push_keys WHERE id = 1", String.class);
        var signer = Signature.getInstance("SHA256withECDSAinP1363Format");
        signer.initSign(KeyFactory.getInstance("EC")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getUrlDecoder().decode(stored))));
        signer.update(data.getBytes(StandardCharsets.UTF_8));
        return data + "." + B64.encodeToString(signer.sign());
    }
}
