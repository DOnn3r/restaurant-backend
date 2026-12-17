package com.restaurant.web;

import com.restaurant.service.OrderService;
import com.restaurant.web.Dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.restaurant.repo.DishRepository;
import com.restaurant.service.KitchenRules;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/kitchen")
@RequiredArgsConstructor
public class KitchenController {

    private final OrderService service;
    private final DishRepository dishes;

    @GetMapping("/tickets")
    public List<Ticket> tickets() {
        var ids = dishes.findAll().stream().filter(KitchenRules::goesToKitchen).map(d -> d.getId()).collect(Collectors.toSet());
        return service.tickets().stream()
                .map(t -> new Ticket(t.orderId(), t.tableLabel(), t.serverName(), t.createdAt(),
                        t.items().stream().filter(i -> ids.contains(i.dishId())).toList()))
                .filter(t -> !t.items().isEmpty()).toList();
    }

    @PatchMapping("/items/{id}/status")
    public OrderItemView status(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        return service.setItemStatus(id, req.status());
    }
}
