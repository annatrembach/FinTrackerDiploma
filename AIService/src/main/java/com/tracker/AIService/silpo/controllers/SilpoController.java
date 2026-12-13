package com.tracker.AIService.silpo.controllers;

import com.tracker.AIService.silpo.config.SilpoProperties;
import com.tracker.AIService.silpo.exceptions.SilpoException;
import com.tracker.AIService.silpo.models.dto.ConnectResponse;
import com.tracker.AIService.silpo.models.dto.SilpoStatusDto;
import com.tracker.AIService.silpo.models.dto.SyncResultDto;
import com.tracker.AIService.silpo.services.SilpoConnectionService;
import com.tracker.AIService.silpo.services.SilpoOAuthService;
import com.tracker.AIService.silpo.services.SilpoSyncService;
import com.tracker.AIService.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/silpo")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
public class SilpoController {

    private final SilpoOAuthService oauth;
    private final SilpoConnectionService connections;
    private final SilpoSyncService sync;
    private final SilpoProperties props;
    private final JwtUtil jwtUtil;

    @PostMapping("/connect")
    public ConnectResponse connect(@RequestHeader("Authorization") String token) {
        return new ConnectResponse(oauth.startAuthorization(jwtUtil.extractUserId(token)));
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String code,
                                         @RequestParam(required = false) String state,
                                         @RequestParam(required = false) String error) {
        String result = "connected";
        if (error != null || code == null || state == null) {
            result = "error";
        } else {
            try {
                var r = oauth.completeAuthorization(code, state);
                connections.saveConnection(r.userId(), r.clientId(), r.tokens());
            } catch (SilpoException e) {
                log.warn("Silpo callback failed: {}", e.getCode());
                result = "error";
            }
        }
        URI target = UriComponentsBuilder.fromUriString(props.frontendRedirect())
                .queryParam("silpo", result).build().toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(target).build();
    }

    @GetMapping("/status")
    public SilpoStatusDto status(@RequestHeader("Authorization") String token) {
        return new SilpoStatusDto(connections.status(jwtUtil.extractUserId(token)));
    }

    @PostMapping("/sync")
    public SyncResultDto sync(@RequestHeader("Authorization") String token) {
        return sync.sync(jwtUtil.extractUserId(token), token);
    }

    @DeleteMapping("/connection")
    public ResponseEntity<Void> disconnect(@RequestHeader("Authorization") String token) {
        connections.disconnect(jwtUtil.extractUserId(token));
        return ResponseEntity.noContent().build();
    }
}