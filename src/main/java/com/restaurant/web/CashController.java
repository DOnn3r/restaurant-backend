package com.restaurant.web;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Clôture de caisse : compare l'argent réellement compté à ce que l'application calcule. */
@RestController
@RequestMapping("/api/cash")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class CashController {
    private static final ZoneId ZONE = ZoneId.of("Indian/Antananarivo");
    private final JdbcTemplate jdbc;

    public record CloseRequest(LocalDate date, BigDecimal opening, BigDecimal counted, BigDecimal keep, String motive) {}

    @GetMapping("/summary")
    public Map<String, Object> summary(@RequestParam(required = false) LocalDate date) {
        var day = date != null ? date : LocalDate.now(ZONE);
        var from = Timestamp.from(day.atStartOfDay(ZONE).toInstant());
        var to = Timestamp.from(day.plusDays(1).atStartOfDay(ZONE).toInstant());
        var sales = jdbc.queryForMap("""
                SELECT COALESCE(SUM(p.amount), 0) AS total, COUNT(DISTINCT p.order_id) AS orders
                FROM order_payments p JOIN customer_orders o ON o.id = p.order_id
                WHERE o.status = 'PAID' AND p.method = 'CASH' AND o.paid_at >= ? AND o.paid_at < ?""", from, to);
        // Dépenses payées avec le tiroir : « reste de la veille » (fond) ou « ventes du jour ». Les autres ne touchent pas le tiroir.
        var fromFloat = jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE date = ? AND paid_from_cash AND from_float", BigDecimal.class, day);
        var fromSales = jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE date = ? AND paid_from_cash AND NOT from_float", BigDecimal.class, day);
        var other = jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE date = ? AND NOT paid_from_cash", BigDecimal.class, day);
        var expenses = fromFloat.add(fromSales);
        var closed = jdbc.queryForList("SELECT opening_float FROM cash_closures WHERE day = ?", BigDecimal.class, day);
        var previous = jdbc.queryForList("SELECT COALESCE(kept_float, counted) FROM cash_closures WHERE day < ? ORDER BY day DESC LIMIT 1", BigDecimal.class, day);
        var opening = !closed.isEmpty() ? closed.get(0) : previous.isEmpty() ? BigDecimal.ZERO : previous.get(0);
        var cashSales = (BigDecimal) sales.get("total");
        var m = new java.util.LinkedHashMap<String, Object>();
        m.put("date", day.toString());
        m.put("opening", opening);
        m.put("cashSales", cashSales);
        m.put("cashOrders", sales.get("orders"));
        m.put("expenses", expenses);
        m.put("expensesFromFloat", fromFloat);
        m.put("expensesFromSales", fromSales);
        m.put("expensesOutsideCash", other);
        m.put("expected", opening.add(cashSales).subtract(expenses));
        m.put("closed", !closed.isEmpty());
        return m;
    }

    @PostMapping("/close")
    public void close(@RequestBody CloseRequest r, Authentication auth) {
        var s = summary(r.date());
        if ((boolean) s.get("closed")) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette journée est déjà clôturée");
        var cashSales = (BigDecimal) s.get("cashSales");
        var expenses = (BigDecimal) s.get("expenses");
        var expected = r.opening().add(cashSales).subtract(expenses);
        if (r.counted().signum() < 0 || r.opening().signum() < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montant invalide");
        var keep = r.keep() == null ? r.counted() : r.keep();
        if (keep.signum() < 0 || keep.compareTo(r.counted()) > 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le fond laissé pour demain ne peut pas dépasser l'argent compté");
        boolean gap = r.counted().compareTo(expected) != 0;
        if (gap && (r.motive() == null || r.motive().isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expliquez l'écart avant de valider");
        jdbc.update("""
                INSERT INTO cash_closures (day, opening_float, cash_sales, expenses, expected, counted, kept_float, motive, closed_by, closed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now())""",
                r.date(), r.opening(), cashSales, expenses, expected, r.counted(), keep,
                r.motive() == null || r.motive().isBlank() ? null : r.motive().trim(), auth.getName());
    }

    @GetMapping("/history")
    public List<Map<String, Object>> history() {
        return jdbc.queryForList("""
            SELECT day, opening_float AS "opening", expected, counted,
                   COALESCE(kept_float, counted) AS "kept",
                   closed_by AS "closedBy", motive
            FROM cash_closures ORDER BY day DESC LIMIT 14""");
    }
}
