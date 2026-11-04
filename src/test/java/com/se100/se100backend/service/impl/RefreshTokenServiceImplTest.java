package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.RefreshToken;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.RefreshTokenRepository;
import com.se100.se100backend.service.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RefreshTokenServiceImplTest {

    private RefreshTokenRepository repository;
    private RefreshTokenServiceImpl service;
    private final List<RefreshToken> saved = new ArrayList<>();
    private final User user = User.builder().userId(7).username("staff01")
            .role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();

    @BeforeEach
    void setUp() {
        repository = mock(RefreshTokenRepository.class);
        service = new RefreshTokenServiceImpl(repository, 604_800_000L);
        when(repository.save(any())).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            token.setTokenId(saved.size() + 1);
            saved.add(token);
            return token;
        });
    }

    @Test
    void create_storesOnlyHashOfRandomToken() {
        String raw = service.create(user);

        RefreshToken stored = saved.get(0);
        assertThat(raw).hasSize(43); // 32 byte Base64URL không padding
        assertThat(stored.getTokenHash()).hasSize(64).isNotEqualTo(raw);
        assertThat(stored.getExpiresAt()).isAfter(LocalDateTime.now().plusDays(6));
        assertThat(service.create(user)).isNotEqualTo(raw);
    }

    @Test
    void rotate_revokesOldTokenAndIssuesNewOne() {
        String raw = service.create(user);
        RefreshToken old = saved.get(0);
        when(repository.findByTokenHashForUpdate(old.getTokenHash())).thenReturn(Optional.of(old));

        RefreshTokenService.RotatedToken rotated = service.rotate(raw);

        assertThat(rotated.refreshToken()).isNotEqualTo(raw);
        assertThat(rotated.user()).isSameAs(user);
        assertThat(old.isRevoked()).isTrue();
        assertThat(old.getReplacedByTokenId()).isEqualTo(saved.get(1).getTokenId());
    }

    @Test
    void rotate_reusedRevokedTokenRevokesAllSessions() {
        RefreshToken revoked = RefreshToken.builder().user(user).tokenHash("h")
                .expiresAt(LocalDateTime.now().plusDays(1)).revokedAt(LocalDateTime.now()).build();
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(revoked));

        assertInvalid(() -> service.rotate("stolen"), ErrorCode.REFRESH_TOKEN_INVALID);
        verify(repository).revokeAllByUserId(eq(7), any());
        verify(repository, never()).save(any());
    }

    @Test
    void rotate_rejectsExpiredUnknownAndLockedUser() {
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.empty());
        assertInvalid(() -> service.rotate("unknown"), ErrorCode.REFRESH_TOKEN_INVALID);

        RefreshToken expired = RefreshToken.builder().user(user).tokenHash("h")
                .expiresAt(LocalDateTime.now().minusSeconds(1)).build();
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(expired));
        assertInvalid(() -> service.rotate("expired"), ErrorCode.REFRESH_TOKEN_INVALID);
        assertThat(expired.isRevoked()).isTrue();

        User locked = User.builder().userId(8).role(UserRole.ADMIN).status(UserStatus.LOCKED).build();
        RefreshToken lockedToken = RefreshToken.builder().user(locked).tokenHash("h2")
                .expiresAt(LocalDateTime.now().plusDays(1)).build();
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(lockedToken));
        assertInvalid(() -> service.rotate("locked"), ErrorCode.ACCOUNT_LOCKED);
        assertThat(lockedToken.isRevoked()).isTrue();
    }

    @Test
    void revoke_returnsOwnerOnlyForActiveToken() {
        RefreshToken token = RefreshToken.builder().user(user).tokenHash("h")
                .expiresAt(LocalDateTime.now().plusDays(1)).build();
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(token));

        assertThat(service.revoke("raw")).contains(user);
        assertThat(token.isRevoked()).isTrue();
        assertThat(service.revoke("raw")).isEmpty();
    }

    private void assertInvalid(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(expected);
    }
}
