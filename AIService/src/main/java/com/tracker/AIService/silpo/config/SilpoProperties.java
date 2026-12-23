package com.tracker.AIService.silpo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "silpo")
public record SilpoProperties(
        @DefaultValue("https://mcp.silpo.ua") String mcpBaseUrl,
        @DefaultValue("/mcp") String mcpEndpoint,
        String redirectUri,
        String frontendRedirect,
        String encryptionKey,
        String clientId,
        String scope,
        @DefaultValue("finance-tracker") String clientName,
        @DefaultValue("10m") Duration stateTtl
) {}