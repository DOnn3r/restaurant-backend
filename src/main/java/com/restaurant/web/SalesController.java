package com.restaurant.web;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.format.annotation.DateTimeFormat;
import java.util.*;

/** Historique des ventes par catégorie puis par plat, du plus vendu au moins vendu. */
@RestController
@RequestMapping("/api/sales")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class SalesController {
    private final JdbcTemplate jdbc;

    @org.springframework.beans.factory.annotation.Value("${app.timezone}")
    private String timezone;

    public record Category(String name, long qty, BigDecimal revenue, int share, Integer deltaPct) {}
    public record Dish(String name, String category, long qty, BigDecimal revenue, BigDecimal price, long[] weekly) {}
    public record Stats(String from, String to, long totalQty, BigDecimal totalRevenue, List<Category> categories, List<Dish> dishes) {}

    private static final String BASE = """
            FROM order_items i JOIN customer_orders o ON o.id = i.order_id
            LEFT JOIN dishes d ON d.id = i.dish_id
            WHERE o.status = 'PAID' AND o.paid_at >= ? AND o.paid_at < ?""";

    @GetMapping("/stats")
    public Stats stats(@RequestParam(defaultValue = "30") int days,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        // Jours calendaires dans le fuseau du restaurant (comme le tableau de bord), ou plage choisie par l'admin.
        var zone = ZoneId.of(timezone);
        Instant start, end;
        if (from != null && to != null) {
            if (to.isBefore(from)) throw Http.bad("La date de fin précède la date de début");
            if (ChronoUnit.DAYS.between(from, to) > 366) throw Http.bad("Période limitée à 366 jours");
            start = from.atStartOfDay(zone).toInstant();
            end = to.plusDays(1).atStartOfDay(zone).toInstant();
        } else {
            days = Math.max(1, Math.min(days, 365));
            var today = LocalDate.now(zone);
            start = today.minusDays(days - 1L).atStartOfDay(zone).toInstant();
            end = today.plusDays(1).atStartOfDay(zone).toInstant();
        }
        var span = Duration.between(start, end);
        var prevStart = start.minus(span);
        var now = Instant.now(); // sert seulement à découper les 8 dernières semaines
        var cats = jdbc.query("SELECT COALESCE(d.category, 'Autres') AS c, SUM(i.quantity) AS q, SUM(i.unit_price * i.quantity) AS r " + BASE + " GROUP BY 1 ORDER BY r DESC",
                (rs, n) -> new Object[]{rs.getString("c"), rs.getLong("q"), rs.getBigDecimal("r")}, Timestamp.from(start), Timestamp.from(end));
        var prev = new HashMap<String, BigDecimal>();
        jdbc.query("SELECT COALESCE(d.category, 'Autres') AS c, SUM(i.unit_price * i.quantity) AS r " + BASE + " GROUP BY 1",
                rs -> { prev.put(rs.getString("c"), rs.getBigDecimal("r")); }, Timestamp.from(prevStart), Timestamp.from(start));
        var total = cats.stream().map(c -> (BigDecimal) c[2]).reduce(BigDecimal.ZERO, BigDecimal::add);
        long totalQty = cats.stream().mapToLong(c -> (Long) c[1]).sum();
        var categories = cats.stream().map(c -> {
            var before = prev.get((String) c[0]);
            Integer delta = before == null || before.signum() == 0 ? null
                    : ((BigDecimal) c[2]).subtract(before).multiply(BigDecimal.valueOf(100)).divide(before, 0, java.math.RoundingMode.HALF_UP).intValue();
            int share = total.signum() == 0 ? 0 : ((BigDecimal) c[2]).multiply(BigDecimal.valueOf(100)).divide(total, 0, java.math.RoundingMode.HALF_UP).intValue();
            return new Category((String) c[0], (Long) c[1], (BigDecimal) c[2], share, delta);
        }).toList();

        // 8 dernières semaines (la plus récente en dernier) pour la courbe de chaque plat.
        var weekly = new HashMap<String, long[]>();
        var weekStart = now.minus(56, ChronoUnit.DAYS);
        jdbc.query("SELECT i.dish_name AS n, FLOOR(EXTRACT(EPOCH FROM (? - o.paid_at)) / 604800)::int AS w, SUM(i.quantity) AS q " + BASE + " GROUP BY 1, 2",
                rs -> { int w = rs.getInt("w"); if (w >= 0 && w < 8) weekly.computeIfAbsent(rs.getString("n"), k -> new long[8])[7 - w] = rs.getLong("q"); },
                Timestamp.from(now), Timestamp.from(weekStart), Timestamp.from(end));
        var dishes = jdbc.query("SELECT i.dish_name AS n, COALESCE(d.category, 'Autres') AS c, SUM(i.quantity) AS q, SUM(i.unit_price * i.quantity) AS r, MAX(i.unit_price) AS p " + BASE + " GROUP BY 1, 2 ORDER BY q DESC",
                (rs, n) -> new Dish(rs.getString("n"), rs.getString("c"), rs.getLong("q"), rs.getBigDecimal("r"), rs.getBigDecimal("p"),
                        weekly.getOrDefault(rs.getString("n"), new long[8])), Timestamp.from(start), Timestamp.from(end));
        return new Stats(start.atZone(zone).toLocalDate().toString(), end.minusSeconds(1).atZone(zone).toLocalDate().toString(),
                totalQty, total, categories, dishes);
    }
}
