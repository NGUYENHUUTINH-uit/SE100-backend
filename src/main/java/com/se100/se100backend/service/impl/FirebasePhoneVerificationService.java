package com.se100.se100backend.service.impl;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.service.PhoneVerificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.Map;

/**
 * Xác minh số điện thoại qua Firebase Phone Auth: client gửi OTP và nhận ID token từ Firebase,
 * backend chỉ kiểm tra chữ ký / hạn / số điện thoại trong token bằng Firebase Admin SDK.
 */
@Slf4j
@Service
public class FirebasePhoneVerificationService implements PhoneVerificationService {

    private static final String APP_NAME = "se100-phone-auth";

    private final String credentialsPath;
    private final long maxAuthAgeSeconds;
    private volatile FirebaseAuth firebaseAuth;

    public FirebasePhoneVerificationService(@Value("${app.firebase.credentials-path:}") String credentialsPath,
                                            @Value("${app.firebase.max-auth-age-seconds:600}") long maxAuthAgeSeconds) {
        this.credentialsPath = credentialsPath;
        this.maxAuthAgeSeconds = maxAuthAgeSeconds;
        if (!StringUtils.hasText(credentialsPath)) {
            log.warn("Chưa cấu hình FIREBASE_CREDENTIALS_PATH: API đăng ký người liên hệ sẽ trả 503");
        }
    }

    @Override
    public String verifyPhoneNumber(String firebaseIdToken) {
        FirebaseToken token;
        try {
            // checkRevoked = true: token của tài khoản Firebase đã bị thu hồi / vô hiệu hoá sẽ bị từ chối
            token = getFirebaseAuth().verifyIdToken(firebaseIdToken, true);
        } catch (FirebaseAuthException | IllegalArgumentException ex) {
            log.info("Firebase ID token không hợp lệ: {}", ex.getMessage());
            throw new AppException(ErrorCode.PHONE_VERIFICATION_FAILED);
        }

        Map<String, Object> claims = token.getClaims();
        if (!"phone".equals(signInProvider(claims))) {
            throw new AppException(ErrorCode.PHONE_VERIFICATION_FAILED);
        }
        // Chỉ chấp nhận token vừa xác minh OTP, tránh dùng lại token cũ (ID token có hạn 1 giờ)
        Object authTime = claims.get("auth_time");
        if (!(authTime instanceof Number seconds)
                || Instant.ofEpochSecond(seconds.longValue()).plusSeconds(maxAuthAgeSeconds).isBefore(Instant.now())) {
            throw new AppException(ErrorCode.PHONE_VERIFICATION_FAILED);
        }
        Object phone = claims.get("phone_number");
        if (!(phone instanceof String phoneNumber) || !StringUtils.hasText(phoneNumber)) {
            throw new AppException(ErrorCode.PHONE_VERIFICATION_FAILED);
        }
        return phoneNumber;
    }

    private static Object signInProvider(Map<String, Object> claims) {
        return claims.get("firebase") instanceof Map<?, ?> firebase ? firebase.get("sign_in_provider") : null;
    }

    private FirebaseAuth getFirebaseAuth() {
        if (firebaseAuth == null) {
            synchronized (this) {
                if (firebaseAuth == null) {
                    firebaseAuth = FirebaseAuth.getInstance(initFirebaseApp());
                }
            }
        }
        return firebaseAuth;
    }

    private FirebaseApp initFirebaseApp() {
        if (!StringUtils.hasText(credentialsPath)) {
            throw new AppException(ErrorCode.PHONE_VERIFICATION_UNAVAILABLE);
        }
        try (InputStream credentials = new FileInputStream(credentialsPath)) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(credentials))
                    .build();
            return FirebaseApp.initializeApp(options, APP_NAME);
        } catch (IOException ex) {
            log.error("Không đọc được file service account Firebase tại {}", credentialsPath, ex);
            throw new AppException(ErrorCode.PHONE_VERIFICATION_UNAVAILABLE);
        }
    }
}
