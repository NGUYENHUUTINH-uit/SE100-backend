package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.entity.RefreshToken;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.RefreshTokenRepository;
import com.se100.se100backend.service.RefreshTokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Slf4j
@Service
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository refreshTokenRepository;
    private final long refreshExpirationMs;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenServiceImpl(RefreshTokenRepository refreshTokenRepository,
                                   @Value("${app.jwt.refresh-expiration}") long refreshExpirationMs) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    @Override
    @Transactional
    public String create(User user) {
        return issue(user).rawToken();
    }

    // Không rollback khi ném AppException: việc thu hồi token (kể cả thu hồi toàn bộ) phải được lưu lại
    @Override
    @Transactional(noRollbackFor = AppException.class)
    public RotatedToken rotate(String rawToken) {
        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        RefreshToken current = refreshTokenRepository.findByTokenHashForUpdate(hash(rawToken))
                .orElseThrow(() -> new AppException(ErrorCode.REFRESH_TOKEN_INVALID));
        User user = current.getUser();

        if (current.isRevoked()) {
            log.warn("Phát hiện dùng lại refresh token đã thu hồi của userId={}, thu hồi toàn bộ phiên", user.getUserId());
            refreshTokenRepository.revokeAllByUserId(user.getUserId(), now);
            throw new AppException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (current.isExpired(now)) {
            current.setRevokedAt(now);
            throw new AppException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (!user.isActive()) {
            current.setRevokedAt(now);
            throw new AppException(ErrorCode.ACCOUNT_LOCKED);
        }

        IssuedToken next = issue(user);
        current.setRevokedAt(now);
        current.setReplacedByTokenId(next.entity().getTokenId());
        return new RotatedToken(user, next.rawToken());
    }

    @Override
    @Transactional
    public Optional<User> revoke(String rawToken) {
        return refreshTokenRepository.findByTokenHashForUpdate(hash(rawToken))
                .filter(token -> !token.isRevoked())
                .map(token -> {
                    token.setRevokedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
                    return token.getUser();
                });
    }

    @Override
    @Transactional
    public void revokeAll(Integer userId) {
        refreshTokenRepository.revokeAllByUserId(userId, LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
    }

    private IssuedToken issue(User user) {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken entity = refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .tokenHash(hash(rawToken))
                .expiresAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE).plus(Duration.ofMillis(refreshExpirationMs)))
                .build());
        return new IssuedToken(rawToken, entity);
    }

    private static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 không khả dụng", ex);
        }
    }

    private record IssuedToken(String rawToken, RefreshToken entity) {
    }
}
