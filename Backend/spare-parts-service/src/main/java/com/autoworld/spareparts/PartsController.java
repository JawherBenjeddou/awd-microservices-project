package com.autoworld.spareparts;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/parts")
public class PartsController {
    private final JdbcTemplate db;

    public PartsController(JdbcTemplate db) { this.db = db; }

    public record Part(long partId, String name, BigDecimal price, int stock) {}
    public record Item(Long partId, Integer quantity) {}
    public record Order(List<Item> items) {}
    public record Line(long partId, String name, BigDecimal unitPrice, int quantity, int stock,
                       BigDecimal lineTotal, boolean available) {}

    @GetMapping("/compatible")
    public Object compatible(@RequestParam String marque) {
        return Map.of("items", db.query("select * from catalogue where brand='*' or lower(brand)=lower(?)",
                (rs, row) -> new Part(rs.getLong("id"), rs.getString("name"), rs.getBigDecimal("price"),
                        rs.getInt("stock")), marque));
    }

    @PostMapping("/availability")
    public Object availability(@RequestBody Order order) {
        if (order.items() == null || order.items().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        List<Line> lines = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Item item : order.items()) {
            if (item == null || item.partId() == null || !seen.add(item.partId()) ||
                    item.quantity() == null || item.quantity() < 1)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            var line = db.query("select * from catalogue where id=?", (rs, row) -> {
                var price = rs.getBigDecimal("price");
                int stock = rs.getInt("stock");
                return new Line(item.partId(), rs.getString("name"), price, item.quantity(), stock,
                        price.multiply(BigDecimal.valueOf(item.quantity())), stock >= item.quantity());
            }, item.partId());
            lines.add(line.stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        }
        return Map.of("lines", lines, "allAvailable", lines.stream().allMatch(Line::available),
                "total", lines.stream().map(Line::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
