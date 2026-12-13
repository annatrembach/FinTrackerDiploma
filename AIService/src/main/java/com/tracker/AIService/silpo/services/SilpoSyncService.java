package com.tracker.AIService.silpo.services;

import com.tracker.AIService.client.TransactionClient;
import com.tracker.AIService.silpo.client.SilpoMcpGateway;
import com.tracker.AIService.silpo.exceptions.SilpoException;
import com.tracker.AIService.silpo.models.ImportedReceipt;
import com.tracker.AIService.silpo.models.dto.ReceiptDto;
import com.tracker.AIService.silpo.models.dto.ReceiptItem;
import com.tracker.AIService.silpo.models.dto.SyncResultDto;
import com.tracker.AIService.silpo.repository.ImportedReceiptRepository;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SilpoSyncService {

    private static final int MAX_DESCRIPTION = 200;

    private final SilpoMcpGateway gateway;
    private final ReceiptMapper mapper;
    private final ImportedReceiptRepository imported;
    private final TransactionClient transactionClient;
    private final ObjectMapper objectMapper;

    public SyncResultDto sync(Long userId, String token) {
        Optional<JsonNode> order = gateway.loadLastOfflineOrder(userId);
        if (order.isEmpty()) return SyncResultDto.noReceipts();

        ReceiptDto receipt = mapper.toReceipt(order.get());

        if (imported.existsByUserIdAndReceiptKey(userId, receipt.externalKey()))
            return SyncResultDto.alreadyImported(receipt.total(), receipt.date(), receipt.items().size());

        ImportedReceipt marker;
        try {
            marker = imported.saveAndFlush(new ImportedReceipt(userId, receipt.externalKey()));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            return SyncResultDto.alreadyImported(receipt.total(), receipt.date(), receipt.items().size());
        }

        try {
            String json = objectMapper.writeValueAsString(Map.of(
                    "amount",          receipt.total().doubleValue(),
                    "type",            "EXPENSE",
                    "description",     describe(receipt),
                    "transactionDate", receipt.date().toString(),
                    "userId",          userId
            ));
            transactionClient.createTransaction(json, token);
        } catch (Exception e) {
            imported.delete(marker);
            throw SilpoException.apiError("Failed to create expense in TransactionService", e);
        }

        return SyncResultDto.imported(receipt.total(), receipt.date(), receipt.items().size());
    }

    private static String describe(ReceiptDto r) {
        String names = r.items().stream().map(ReceiptItem::name)
                .filter(n -> n != null && !n.isBlank()).limit(5).collect(Collectors.joining(", "));
        String text = "Сільпо" + (names.isEmpty() ? "" : ": " + names) + (r.items().size() > 5 ? "…" : "");
        return text.length() <= MAX_DESCRIPTION ? text : text.substring(0, MAX_DESCRIPTION - 1) + "…";
    }
}