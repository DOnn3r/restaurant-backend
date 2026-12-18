package com.restaurant.web;

import com.restaurant.domain.OrderItem;
import com.restaurant.repo.OrderItemRepository;
import com.restaurant.service.OrderService;
import com.restaurant.web.Dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.restaurant.repo.DishRepository;
import com.restaurant.service.KitchenRules;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/kitchen")
@RequiredArgsConstructor
public class KitchenController {

    private final OrderService service;
    private final DishRepository dishes;
    private final OrderItemRepository itemRepo;

    @org.springframework.beans.factory.annotation.Value("${app.timezone}")
    private String timezone;

    @GetMapping("/tickets")
    public List<Ticket> tickets() {
        var ids = dishes.findAll().stream().filter(KitchenRules::goesToKitchen).map(d -> d.getId()).collect(Collectors.toSet());
        return service.tickets().stream()
                .map(t -> new Ticket(t.orderId(), t.tableLabel(), t.serverName(), t.createdAt(),
                        // L'écran cuisine ne montre que ce qu'il reste à préparer : un plat envoyé disparaît.
                        t.items().stream().filter(i -> ids.contains(i.dishId())
                                && (i.status() == OrderItem.Status.PENDING || i.status() == OrderItem.Status.PREPARING)).toList()))
                .filter(t -> !t.items().isEmpty()).toList();
    }

    /** Nombre de plats envoyés à la salle aujourd'hui (prêts ou déjà servis). */
    @GetMapping("/summary")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public KitchenSummary summary() {
        var ids = dishes.findAll().stream().filter(KitchenRules::goesToKitchen).map(d -> d.getId()).collect(Collectors.toSet());
        var zone = ZoneId.of(timezone);
        var since = LocalDate.now(zone).atStartOfDay(zone).toInstant();
        long sent = itemRepo.findSince(since, List.of(OrderItem.Status.READY, OrderItem.Status.SERVED)).stream()
                .filter(i -> i.getDish() != null && ids.contains(i.getDish().getId())).count();
        return new KitchenSummary(sent);
    }

    @PatchMapping("/items/{id}/status")
    public OrderItemView status(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        return service.setItemStatus(id, req.status());
    }
}
