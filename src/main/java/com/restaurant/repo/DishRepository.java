package com.restaurant.repo;

import com.restaurant.domain.Dish;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DishRepository extends JpaRepository<Dish, Long> {
    List<Dish> findAllByOrderByCategoryAscNameAsc();

    @org.springframework.data.jpa.repository.Query(value = """
            SELECT i.dish_id, SUM(i.quantity) FROM order_items i
            JOIN customer_orders o ON o.id = i.order_id
            WHERE o.status <> 'CANCELLED' AND i.dish_id IS NOT NULL GROUP BY i.dish_id""", nativeQuery = true)
    List<Object[]> soldQuantities();
}
