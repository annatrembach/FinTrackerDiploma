package com.tracker.AIService.silpo.services;

import com.tracker.AIService.silpo.exceptions.SilpoException;
import com.tracker.AIService.silpo.models.dto.ReceiptDto;
import com.tracker.AIService.silpo.models.dto.ReceiptItem;
import com.tracker.AIService.silpo.util.JsonPaths;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Component
public class ReceiptMapper {

    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");

    public ReceiptDto toReceipt(JsonNode order) {
        List<ReceiptItem> items = new ArrayList<>();
        for (JsonNode p : order.path("products")) {
            items.add(new ReceiptItem(
                    JsonPaths.text(p, "name", "title", "productName"),
                    JsonPaths.text(p, "lagerId"),
                    JsonPaths.decimal(p, "quantity", "qty", "count"),
                    JsonPaths.decimal(p, "price", "sum", "total")));
        }

        BigDecimal total = JsonPaths.decimal(order, "sum", "total", "totalSum", "totalAmount", "amount");
        if (total == null) {
            total = items.stream().map(ReceiptItem::lineTotal)
                    .filter(v -> v != null).reduce(BigDecimal::add).orElse(null);
        }
        if (total == null || total.signum() <= 0)
            throw SilpoException.unparseable("Cannot determine receipt total; adjust ReceiptMapper");

        LocalDate date = parseDate(JsonPaths.text(order, "createdAt", "date", "created"));
        String key = JsonPaths.text(order, "id", "orderId", "receiptId", "checkId");
        if (key == null) key = fingerprint(date, total, items);
        return new ReceiptDto(key, date, total, "UAH", items);
    }

    private static LocalDate parseDate(String raw) {
        if (raw != null) {
            try { return OffsetDateTime.parse(raw).atZoneSameInstant(KYIV).toLocalDate(); } catch (DateTimeParseException ignored) {}
            try { return LocalDateTime.parse(raw).toLocalDate(); } catch (DateTimeParseException ignored) {}
            try { return LocalDate.parse(raw); } catch (DateTimeParseException ignored) {}
        }
        return LocalDate.now(KYIV);
    }

    private static String fingerprint(LocalDate date, BigDecimal total, List<ReceiptItem> items) {
        String lagers = items.stream().map(i -> String.valueOf(i.lagerId()))
                .sorted().reduce("", (a, b) -> a + "," + b);
        String src = date + "|" + total.stripTrailingZeros().toPlainString() + "|" + lagers;
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(src.getBytes(StandardCharsets.UTF_8));
            return "fp:" + HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}