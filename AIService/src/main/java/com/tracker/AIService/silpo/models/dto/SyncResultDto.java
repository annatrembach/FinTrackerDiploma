package com.tracker.AIService.silpo.models.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SyncResultDto(String result, BigDecimal amount, LocalDate date, int itemsCount) {
    public static SyncResultDto imported(BigDecimal a, LocalDate d, int n) { return new SyncResultDto("IMPORTED", a, d, n); }
    public static SyncResultDto alreadyImported(BigDecimal a, LocalDate d, int n) { return new SyncResultDto("ALREADY_IMPORTED", a, d, n); }
    public static SyncResultDto noReceipts() { return new SyncResultDto("NO_RECEIPTS", null, null, 0); }
}

