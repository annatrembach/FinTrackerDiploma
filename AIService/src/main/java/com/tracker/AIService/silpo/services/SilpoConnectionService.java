package com.tracker.AIService.silpo.services;

import com.tracker.AIService.silpo.exceptions.SilpoException;
import com.tracker.AIService.silpo.models.SilpoConnection;
import com.tracker.AIService.silpo.repository.SilpoConnectionRepository;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class SilpoConnectionService {

    private static final Duration SKEW = Duration.ofSeconds(60);

    private final SilpoConnectionRepository repository;
    private final TokenCipher cipher;
    private final SilpoOAuthService oauth;

    @Transactional
    public void saveConnection(Long userId, String clientId, SilpoOAuthService.TokenSet tokens) {
        SilpoConnection c = repository.findByUserId(userId).orElseGet(SilpoConnection::new);
        c.setUserId(userId);
        c.setClientId(clientId);
        c.setRefreshTokenEnc(null);
        apply(c, tokens);
        repository.save(c);
    }

    @Transactional(readOnly = true)
    public String status(Long userId) {
        return repository.findByUserId(userId).map(c -> c.getStatus().name()).orElse("NOT_CONNECTED");
    }

    @Transactional
    public void disconnect(Long userId) { repository.deleteByUserId(userId); }

    @Transactional(noRollbackFor = SilpoException.class)
    public String validAccessToken(Long userId, boolean forceRefresh) {
        SilpoConnection c = repository.findByUserIdForUpdate(userId)
                .orElseThrow(SilpoException::notConnected);

        if (c.getStatus() == SilpoConnection.Status.RECONNECT_REQUIRED) throw SilpoException.reauthRequired(null);

        boolean fresh = c.getExpiresAt() == null || c.getExpiresAt().isAfter(Instant.now().plus(SKEW));
        if (fresh && !forceRefresh) return cipher.decrypt(c.getAccessTokenEnc());

        if (c.getRefreshTokenEnc() == null) return markReauth(c, null);
        try {
            var tokens = oauth.refresh(c.getClientId(), cipher.decrypt(c.getRefreshTokenEnc()));
            apply(c, tokens);
            repository.save(c);
            return tokens.accessToken();
        } catch (SilpoException e) {
            if (e.getCode() == SilpoException.Code.REAUTH_REQUIRED) return markReauth(c, e);
            throw e;
        }
    }

    private String markReauth(SilpoConnection c, Throwable cause) {
        c.setStatus(SilpoConnection.Status.RECONNECT_REQUIRED);
        repository.save(c);
        throw SilpoException.reauthRequired(cause);
    }

    private void apply(SilpoConnection c, SilpoOAuthService.TokenSet t) {
        c.setAccessTokenEnc(cipher.encrypt(t.accessToken()));
        if (t.refreshToken() != null) c.setRefreshTokenEnc(cipher.encrypt(t.refreshToken()));
        c.setExpiresAt(t.expiresAt());
        if (t.scope() != null) c.setScope(t.scope());
        c.setStatus(SilpoConnection.Status.CONNECTED);
    }
}