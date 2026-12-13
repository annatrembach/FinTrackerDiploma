package com.tracker.AIService.silpo.client;

import com.tracker.AIService.silpo.config.SilpoProperties;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
public class SilpoMcpClientFactory {

    private final SilpoProperties props;

    public McpSyncClient create(String accessToken) {
        var transport = HttpClientStreamableHttpTransport.builder(props.mcpBaseUrl())
                .endpoint(props.mcpEndpoint())
                .customizeRequest(r -> r.header("Authorization", "Bearer " + accessToken))
                .build();

        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(30))
                .clientInfo(new McpSchema.Implementation("finance-tracker", "1.0.0"))
                .build();
        client.initialize();
        return client;
    }
}
