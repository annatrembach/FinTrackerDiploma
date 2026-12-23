package com.tracker.AIService.silpo.services;

import com.tracker.AIService.silpo.config.SilpoProperties;
import com.tracker.AIService.silpo.exceptions.SilpoException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
public class SilpoOAuthService {

    public record TokenSet(String accessToken, String refreshToken, Instant expiresAt, String scope) {}
    public record AuthResult(Long userId, String clientId, TokenSet tokens) {}
    private record AuthServerMetadata(String authorizationEndpoint, String tokenEndpoint, String registrationEndpoint) {}

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SilpoProperties props;
    private final PkceStateStore stateStore;
    private final RestClient http;

    private volatile AuthServerMetadata metadata;
    private volatile String registeredClientId;

    public SilpoOAuthService(SilpoProperties props, PkceStateStore stateStore, RestClient.Builder builder) {
        this.props = props;
        this.stateStore = stateStore;
        this.http = builder.build();
    }

    // public API

    public String startAuthorization(Long userId) {
        AuthServerMetadata meta = metadata();
        String clientId = clientId(meta);
        String verifier = randomUrlSafe(64);
        String state = randomUrlSafe(32);

        stateStore.put(state, new PkceStateStore.Entry(
                userId, verifier, clientId, Instant.now().plus(props.stateTtl())));

        UriComponentsBuilder b = UriComponentsBuilder.fromUriString(meta.authorizationEndpoint())
                .queryParam("response_type", "code")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", props.redirectUri())
                .queryParam("code_challenge", challenge(verifier))
                .queryParam("code_challenge_method", "S256")
                .queryParam("state", state)
                .queryParam("resource", resourceUri());
        if (StringUtils.hasText(props.scope())) b.queryParam("scope", props.scope());
        return b.build().encode().toUriString();
    }

    public AuthResult completeAuthorization(String code, String state) {
        PkceStateStore.Entry entry = stateStore.consume(state).orElseThrow(SilpoException::invalidState);

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", props.redirectUri());
        form.add("client_id", entry.clientId());
        form.add("code_verifier", entry.codeVerifier());
        form.add("resource", resourceUri());

        return new AuthResult(entry.userId(), entry.clientId(), tokenRequest(form, false));
    }

    public TokenSet refresh(String clientId, String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("refresh_token", refreshToken);
        form.add("client_id", clientId);
        form.add("resource", resourceUri());
        return tokenRequest(form, true);
    }

    // ---- token endpoint ----

    private TokenSet tokenRequest(MultiValueMap<String, String> form, boolean isRefresh) {
        JsonNode body;
        try {
            body = http.post()
                    .uri(metadata().tokenEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException e) {
            log.warn("Silpo token endpoint answered {}", e.getStatusCode().value());
            throw isRefresh
                    ? SilpoException.reauthRequired(e)
                    : SilpoException.apiError("Silpo rejected the authorization code", e);
        } catch (RestClientException e) {
            throw SilpoException.apiError("Silpo token endpoint is unavailable", e);
        }

        if (body == null || !body.hasNonNull("access_token"))
            throw SilpoException.apiError("Silpo token response has no access_token", null);

        Instant expiresAt = body.hasNonNull("expires_in")
                ? Instant.now().plusSeconds(body.get("expires_in").asLong()) : null;
        return new TokenSet(
                body.get("access_token").asText(),
                body.hasNonNull("refresh_token") ? body.get("refresh_token").asText() : null,
                expiresAt,
                body.hasNonNull("scope") ? body.get("scope").asText() : null);
    }

    // discovery + DCR

    private AuthServerMetadata metadata() {
        AuthServerMetadata m = metadata;
        if (m == null) {
            synchronized (this) {
                if (metadata == null) metadata = discover();
                m = metadata;
            }
        }
        return m;
    }

    private AuthServerMetadata discover() {
        String resource = resourceUri();

        String asIssuer = trimSlash(props.mcpBaseUrl());
        Optional<JsonNode> prm = fetchJson(wellKnown(resource, "oauth-protected-resource"))
                .or(() -> fetchJson(wellKnown(props.mcpBaseUrl(), "oauth-protected-resource")));
        if (prm.isPresent()) {
            JsonNode servers = prm.get().path("authorization_servers");
            if (servers.isArray() && !servers.isEmpty()) asIssuer = trimSlash(servers.get(0).asText());
        }

        final String issuer = asIssuer;
        JsonNode asm = fetchJson(wellKnown(issuer, "oauth-authorization-server"))
                .or(() -> fetchJson(wellKnown(issuer, "openid-configuration")))
                .orElseThrow(() -> SilpoException.apiError("OAuth discovery failed for Silpo", null));

        String authz = asm.path("authorization_endpoint").asText(null);
        String token = asm.path("token_endpoint").asText(null);
        if (authz == null || token == null)
            throw SilpoException.apiError("Silpo OAuth metadata has no authorization/token endpoint", null);
        return new AuthServerMetadata(authz, token, asm.path("registration_endpoint").asText(null));
    }

    private String clientId(AuthServerMetadata meta) {
        if (StringUtils.hasText(props.clientId())) return props.clientId();
        String id = registeredClientId;
        if (id == null) {
            synchronized (this) {
                if (registeredClientId == null) registeredClientId = register(meta);
                id = registeredClientId;
            }
        }
        return id;
    }

    private String register(AuthServerMetadata meta) {
        if (meta.registrationEndpoint() == null)
            throw SilpoException.apiError("Silpo has no registration endpoint; set silpo.client-id", null);
        Map<String, Object> req = Map.of(
                "client_name", props.clientName(),
                "redirect_uris", List.of(props.redirectUri()),
                "grant_types", List.of("authorization_code", "refresh_token"),
                "response_types", List.of("code"),
                "token_endpoint_auth_method", "none");
        try {
            JsonNode res = http.post().uri(meta.registrationEndpoint())
                    .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                    .body(req).retrieve().body(JsonNode.class);
            if (res == null || !res.hasNonNull("client_id"))
                throw SilpoException.apiError("Silpo DCR response has no client_id", null);
            String id = res.get("client_id").asText();
            log.info("Registered OAuth client at Silpo (client_id={})", id);
            return id;
        } catch (RestClientException e) {
            throw SilpoException.apiError("Silpo client registration failed", e);
        }
    }

    // helpers

    private Optional<JsonNode> fetchJson(String url) {
        try {
            return Optional.ofNullable(http.get().uri(url).accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(JsonNode.class));
        } catch (RestClientException e) {
            log.debug("GET {} failed: {}", url, e.getMessage());
            return Optional.empty();
        }
    }

    private String resourceUri() { return trimSlash(props.mcpBaseUrl()) + props.mcpEndpoint(); }

    private static String wellKnown(String url, String name) {
        URI u = URI.create(url);
        String origin = u.getScheme() + "://" + u.getAuthority();
        String path = (u.getPath() == null || u.getPath().equals("/")) ? "" : u.getPath();
        return origin + "/.well-known/" + name + path;
    }

    private static String trimSlash(String s) { return s.endsWith("/") ? s.substring(0, s.length() - 1) : s; }

    private static String randomUrlSafe(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String challenge(String verifier) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}