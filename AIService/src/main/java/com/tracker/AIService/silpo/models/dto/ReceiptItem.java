package com.tracker.AIService.silpo.models.dto;

import java.math.BigDecimal;

public record ReceiptItem(String name, String lagerId, BigDecimal quantity, BigDecimal price) {
    public BigDecimal lineTotal() {
        if (price == null) return null;
        return quantity == null ? price : price.multiply(quantity);
    }
}

