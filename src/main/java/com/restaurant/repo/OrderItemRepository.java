package com.restaurant.repo;

import com.restaurant.domain.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    boolean existsByDishId(Long dishId);

    @Query("select i from OrderItem i where i.createdAt >= :since and i.status in :statuses")
    List<OrderItem> findSince(@Param("since") Instant since, @Param("statuses") Collection<OrderItem.Status> statuses);
}
