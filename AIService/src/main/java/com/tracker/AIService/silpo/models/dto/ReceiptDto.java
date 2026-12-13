package com.tracker.AIService.silpo.models.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReceiptDto(String externalKey, LocalDate date, BigDecimal total,
                         String currency, List<ReceiptItem> items) {}

