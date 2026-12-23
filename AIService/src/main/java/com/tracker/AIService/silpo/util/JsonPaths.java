package com.tracker.AIService.silpo.util;

import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;

public final class JsonPaths {
    private JsonPaths() {}

    public static String text(JsonNode node, String... names) {
        if (node == null) return null;
        for (String name : names) {
            JsonNode v = node.path(name);
            if (!v.isMissingNode() && !v.isNull() && !v.asText().isBlank()) return v.asText();
        }
        return null;
    }

    public static BigDecimal decimal(JsonNode node, String... names) {
        if (node == null) return null;
        for (String name : names) {
            JsonNode v = node.path(name);
            if (v.isMissingNode() || v.isNull()) continue;
            if (v.isNumber()) return v.decimalValue();
            try {
                return new BigDecimal(v.asText().trim().replace(',', '.'));
            } catch (NumberFormatException ignored) { }
        }
        return null;
    }
}