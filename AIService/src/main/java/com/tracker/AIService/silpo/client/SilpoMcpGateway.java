package com.tracker.AIService.silpo.client;

import com.tracker.AIService.silpo.exceptions.SilpoException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.tracker.AIService.silpo.services.SilpoConnectionService;
import com.tracker.AIService.silpo.util.JsonPaths;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class SilpoMcpGateway {

    private final SilpoMcpClientFactory factory;
    private final SilpoConnectionService connections;
    private final ObjectMapper mapper;

    public Optional<JsonNode> loadLastOfflineOrder(Long userId) {
        try {
            return fetch(connections.validAccessToken(userId, false));
        } catch (SilpoException e) {
            if (e.getCode() != SilpoException.Code.AUTH_REJECTED) throw e;
            try {
                return fetch(connections.validAccessToken(userId, true));
            } catch (SilpoException again) {
                if (again.getCode() == SilpoException.Code.AUTH_REJECTED)
                    throw SilpoException.reauthRequired(again);
                throw again;
            }
        }
    }

    private Optional<JsonNode> fetch(String accessToken) {
        McpSyncClient client = null;
        try {
            client = factory.create(accessToken);

            JsonNode myCart = call(client, "silpo_get_my_shopping_cart", Map.of());
            String cartId = JsonPaths.text(myCart, "shoppingCartId", "cartId", "id");
            if (cartId == null) cartId = JsonPaths.text(myCart.path("cart"), "id", "shoppingCartId");
            if (cartId == null) throw SilpoException.cartNotReady("Silpo cart id not found in response");

            JsonNode root = call(client, "silpo_get_shopping_cart_by_id", Map.of("shoppingCartId", cartId));
            JsonNode cart = root.has("cart") ? root.get("cart") : root;

            String branchId = JsonPaths.text(cart.path("shipments").path(0), "branchId");
            String deliveryType = JsonPaths.text(cart, "deliveryType");
            String tsStart = JsonPaths.text(cart.path("timeslot"), "start");
            String tsEnd = JsonPaths.text(cart.path("timeslot"), "end");
            if (branchId == null || deliveryType == null || tsStart == null || tsEnd == null)
                throw SilpoException.cartNotReady(
                        "Silpo cart has no branch/timeslot yet (try adding any item to the cart in Silpo)");

            Map<String, Object> args = new HashMap<>();
            args.put("branchId", branchId);
            args.put("deliveryType", deliveryType);
            args.put("timeslotStart", tsStart);
            args.put("timeslotEnd", tsEnd);
            args.put("limit", 1);
            JsonNode orders = call(client, "silpo_get_my_offline_orders", args).path("orders");

            return orders.isArray() && !orders.isEmpty() ? Optional.of(orders.get(0)) : Optional.empty();

        } catch (SilpoException e) {
            throw e;
        } catch (RuntimeException e) {
            if (looksUnauthorized(e.getMessage())) throw SilpoException.authRejected();
            throw SilpoException.apiError("Silpo MCP call failed", e);
        } finally {
            if (client != null) {
                try { client.closeGracefully(); } catch (RuntimeException ignored) { }
            }
        }
    }

    private JsonNode call(McpSyncClient client, String tool, Map<String, Object> args) {
        McpSchema.CallToolResult res = client.callTool(new McpSchema.CallToolRequest(tool, args));
        String text = res.content().stream()
                .filter(McpSchema.TextContent.class::isInstance)
                .map(McpSchema.TextContent.class::cast)
                .map(McpSchema.TextContent::text)
                .collect(Collectors.joining("\n"));

        if (Boolean.TRUE.equals(res.isError())) {
            if (looksUnauthorized(text)) throw SilpoException.authRejected();
            throw SilpoException.apiError("Silpo tool " + tool + " returned an error", null);
        }
        try {
            return mapper.readTree(text);
        } catch (JacksonException e) {
            throw SilpoException.apiError("Silpo tool " + tool + " returned non-JSON", e);
        }
    }

    private static boolean looksUnauthorized(String s) {
        if (s == null) return false;
        String l = s.toLowerCase();
        return l.contains("401") || l.contains("unauthorized") || l.contains("invalid_token");
    }
}
