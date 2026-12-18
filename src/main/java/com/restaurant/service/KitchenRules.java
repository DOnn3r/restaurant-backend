package com.restaurant.service;

import com.restaurant.domain.Dish;
import java.text.Normalizer;

/**
 * Seuls vont en cuisine (et notifient la cuisine) : mine sao, soupes, snacks (hors nems et sambos)
 * et boissons (hors jus naturels). Le reste est servi directement par la salle.
 */
public final class KitchenRules {
    private KitchenRules() {}

    public static boolean goesToKitchen(Dish d) {
        String name = plain(d.getName());
        String text = plain(d.getCategory()) + " " + name;
        if (name.matches(".*\\b(nems?|sambos?|samoussas?)\\b.*")) return false;
        // Jus naturels : préparés au bar / servis directement (le nom ou la catégorie contient « jus » et « naturel »).
        if (text.matches(".*\\bjus\\b.*\\bnaturel(le)?s?\\b.*") || text.matches(".*\\bnaturel(le)?s?\\b.*\\bjus\\b.*")) return false;
        return text.matches(".*\\b(boissons?|mine ?sao|misao|soupes?|snacks?)\\b.*");
    }

    private static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }
}
