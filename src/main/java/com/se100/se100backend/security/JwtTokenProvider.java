package com.se100.se100backend.security;

import com.se100.se100backend.entity.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

@Slf4j
@Component
public class JwtTokenProvider {

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration}")
    private long jwtExpiration;

    private static final int MIN_SECRET_BYTES = 32; // HS256 cần khóa >= 256 bit (RFC 7518 §3.2)

    private SecretKey signingKey;

    /**
     * Kiểm tra khóa ngay khi khởi động, thay vì để lần đăng nhập đầu tiên trả lỗi 500.
     * Lưu ý: dotenv-java coi '#' là bắt đầu comment nên secret chứa '#' bị cắt ngắn âm thầm.
     */
    @PostConstruct
    void initSigningKey() {
        byte[] keyBytes = jwtSecret == null ? new byte[0] : jwtSecret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET chỉ có " + keyBytes.length + " byte, cần tối thiểu "
                    + MIN_SECRET_BYTES + " byte. Tạo khóa mới bằng: openssl rand -base64 48 "
                    + "(không dùng ký tự '#' trong .env vì phần sau '#' bị coi là comment).");
        }
        signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public long getJwtExpiration() {
        return jwtExpiration;
    }

    private SecretKey getSigningKey() {
        return signingKey;
    }

    public String generateToken(User user) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + jwtExpiration);

        return Jwts.builder()
                .subject(user.getUsername())
                .claim("userId", user.getUserId())
                .claim("role", "ROLE_" + user.getRole().name())
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }

    public String getUsernameFromJwt(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        return claims.getSubject();
    }

    public boolean validateToken(String authToken) {
        try {
            Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(authToken);
            return true;
        } catch (MalformedJwtException ex) {
            log.error("Token JWT không đúng định dạng");
        } catch (ExpiredJwtException ex) {
            log.error("Token JWT đã hết hạn");
        } catch (UnsupportedJwtException ex) {
            log.error("Token JWT không được hỗ trợ");
        } catch (IllegalArgumentException ex) {
            log.error("Chuỗi claims JWT rỗng");
        }
        return false;
    }
}
