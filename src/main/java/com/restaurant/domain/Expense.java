package com.restaurant.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "expenses")
@Getter @Setter @NoArgsConstructor
public class Expense {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private String category;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private LocalDate date;

    /** Payée avec l'argent du tiroir : seules ces dépenses réduisent l'attendu de la clôture de caisse. */
    @Column(name = "paid_from_cash", nullable = false)
    private boolean paidFromCash = false;

    /** Prise sur le reste de la veille (fond de caisse) plutôt que sur les ventes du jour. Sans effet si paidFromCash = false. */
    @Column(name = "from_float", nullable = false)
    private boolean fromFloat = false;
}
