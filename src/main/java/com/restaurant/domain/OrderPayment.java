package com.restaurant.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Une part du règlement d'une commande (une commande peut être payée avec plusieurs moyens). */
@Entity
@Table(name = "order_payments")
@Getter @Setter @NoArgsConstructor
public class OrderPayment {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private CustomerOrder order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CustomerOrder.Payment method;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;
}
