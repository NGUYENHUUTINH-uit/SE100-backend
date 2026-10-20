package com.se100.se100backend.service.impl;

import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FirebasePhoneVerificationServiceTest {

    @Test
    void returnsServiceUnavailableWhenCredentialsNotConfigured() {
        FirebasePhoneVerificationService service = new FirebasePhoneVerificationService("", 600);

        assertThatThrownBy(() -> service.verifyPhoneNumber("any-token"))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PHONE_VERIFICATION_UNAVAILABLE);
    }

    @Test
    void returnsServiceUnavailableWhenCredentialsFileMissing() {
        FirebasePhoneVerificationService service = new FirebasePhoneVerificationService("/khong/ton/tai.json", 600);

        assertThatThrownBy(() -> service.verifyPhoneNumber("any-token"))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PHONE_VERIFICATION_UNAVAILABLE);
    }
}
