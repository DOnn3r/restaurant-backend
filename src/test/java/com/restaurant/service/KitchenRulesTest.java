package com.restaurant.service;

import com.restaurant.domain.Dish;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KitchenRulesTest {

    private static boolean kitchen(String category, String name) {
        Dish d = new Dish();
        d.setCategory(category);
        d.setName(name);
        return KitchenRules.goesToKitchen(d);
    }

    @Test
    void goesToKitchen() {
        assertEquals(true, kitchen("Mine sao", "Mine sao poulet"));
        assertEquals(true, kitchen("Soupes", "Soupe chinoise"));
        assertEquals(true, kitchen("Snacks", "Frites"));
        assertEquals(true, kitchen("Boissons", "Coca-Cola 33 cl"));
        assertEquals(true, kitchen("Boissons", "THB 65 cl"));
    }

    @Test
    void servedDirectly() {
        assertEquals(false, kitchen("Snacks", "Nems (8 pièces)"));
        assertEquals(false, kitchen("Snacks", "Sambos (6 pièces)"));
        assertEquals(false, kitchen("Boissons", "Jus naturel ananas"));
        assertEquals(false, kitchen("Boissons", "Jus de citron naturel"));
        assertEquals(false, kitchen("Jus naturels", "Jus de mangue"));
        assertEquals(false, kitchen("Grillade", "Brochette de zébu"));
    }
}
