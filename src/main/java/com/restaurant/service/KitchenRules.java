package com.restaurant.service;

import com.restaurant.domain.Dish;
import java.text.Normalizer;

/** Seuls boissons, mine sao, soupes et snacks (hors nem et sambos) vont en cuisine. */
public final class KitchenRules {
    private KitchenRules() {}

    public static boolean goesToKitchen(Dish d) {
        String name = plain(d.getName());
        String text = plain(d.getCategory()) + " " + name;
        if (name.matches(".*\\b(nems?|sambos?|samoussas?)\\b.*")) return false;
        return text.matches(".*\\b(boissons?|mine ?sao|misao|soupes?|snacks?)\\b.*");
    }

    private static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }
}
