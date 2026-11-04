package com.se100.se100backend.security;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    private static JwtTokenProvider provider(String secret) {
        JwtTokenProvider provider = new JwtTokenProvider();
        ReflectionTestUtils.setField(provider, "jwtSecret", secret);
        ReflectionTestUtils.setField(provider, "jwtExpiration", 60_000L);
        return provider;
    }

    @Test
    void rejectsSecretShorterThan32BytesAtStartup() {
        // 30 byte: đúng trường hợp secret bị dotenv cắt tại ký tự '#'
        JwtTokenProvider provider = provider("a".repeat(30));

        assertThatThrownBy(provider::initSigningKey)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("30 byte")
                .hasMessageContaining("openssl rand -base64 48");
    }

    @Test
    void rejectsMissingSecret() {
        assertThatThrownBy(provider(null)::initSigningKey).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void issuesAndValidatesTokenWith32ByteSecret() {
        JwtTokenProvider provider = provider("b".repeat(32));
        provider.initSigningKey();
        User user = User.builder().userId(1).username("admin").role(UserRole.ADMIN).build();

        String token = provider.generateToken(user);

        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getUsernameFromJwt(token)).isEqualTo("admin");
    }
}
