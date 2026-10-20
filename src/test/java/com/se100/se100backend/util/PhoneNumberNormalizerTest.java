package com.se100.se100backend.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumberNormalizerTest {

    @ParameterizedTest
    @ValueSource(strings = {"0912345678", "0912 345 678", "091-234-5678", "84912345678", "+84912345678", "0084912345678"})
    void normalizesVietnameseFormatsToE164(String input) {
        assertThat(PhoneNumberNormalizer.normalize(input)).contains("+84912345678");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "abc", "123", "+0912345678", "09123456789012345"})
    void rejectsInvalidNumbers(String input) {
        assertThat(PhoneNumberNormalizer.normalize(input)).isEmpty();
    }
}
