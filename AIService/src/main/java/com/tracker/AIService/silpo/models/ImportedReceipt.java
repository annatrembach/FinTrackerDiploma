package com.tracker.AIService.silpo.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "imported_receipt",
        uniqueConstraints = @UniqueConstraint(name = "uq_imported_receipt", columnNames = {"user_id", "receipt_key"}))
@Getter @NoArgsConstructor
public class ImportedReceipt {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "receipt_key", nullable = false, length = 128)
    private String receiptKey;

    @Column(name = "source", nullable = false, length = 32)
    private String source = "SILPO";

    @Column(name = "imported_at", nullable = false)
    private Instant importedAt = Instant.now();

    public ImportedReceipt(Long userId, String receiptKey) {
        this.userId = userId;
        this.receiptKey = receiptKey;
    }
}
