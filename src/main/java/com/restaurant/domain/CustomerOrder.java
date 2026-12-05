package com.restaurant.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "customer_orders")
@Getter @Setter @NoArgsConstructor
public class CustomerOrder {
    public enum Status { OPEN, PAID, CANCELLED }
    public enum Payment { CASH, CARD, MVOLA, ORANGE_MONEY, AIRTEL_MONEY, OTHER }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "dining_table_id")
    private DiningTable diningTable;

    @ManyToOne(optional = false)
    @JoinColumn(name = "server_id")
    private AppUser server;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.OPEN;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant paidAt;

    /** Remise accordée à l'encaissement (montant déjà calculé) et son motif éventuel. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(length = 120)
    private String discountReason;

    /** Pourboire : en plus de l'addition, il ne fait pas partie du chiffre d'affaires. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal tipAmount = BigDecimal.ZERO;

    /** Taux de TVA (en %) appliqué au moment de l'encaissement et TVA incluse dans le total net (prix TTC). */
    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OrderPayment> payments = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    /** Somme des plats, avant remise. */
    public BigDecimal total() {
        return items.stream().map(OrderItem::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Total après remise (TVA incluse) : c'est le chiffre d'affaires de la commande. */
    public BigDecimal netTotal() {
        return total().subtract(discountAmount);
    }

    /** Montant réellement réglé par le client : total net + pourboire. */
    public BigDecimal amountDue() {
        return netTotal().add(tipAmount);
    }
}
