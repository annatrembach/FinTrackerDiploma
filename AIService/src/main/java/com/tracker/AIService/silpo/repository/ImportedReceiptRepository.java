package com.tracker.AIService.silpo.repository;

import com.tracker.AIService.silpo.models.ImportedReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportedReceiptRepository extends JpaRepository<ImportedReceipt, Long> {
    boolean existsByUserIdAndReceiptKey(Long userId, String receiptKey);
}