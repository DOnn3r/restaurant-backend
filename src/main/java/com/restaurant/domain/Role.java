package com.restaurant.domain;

public enum Role {
    ADMIN, SERVEUR, CUISINIER, SERVEUR_CUISINIER;

    public boolean peutServir() { return this == SERVEUR || this == SERVEUR_CUISINIER; }

    public boolean peutCuisiner() { return this == CUISINIER || this == SERVEUR_CUISINIER; }
}
