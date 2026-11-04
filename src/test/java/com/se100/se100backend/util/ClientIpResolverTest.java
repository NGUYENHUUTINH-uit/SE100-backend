package com.se100.se100backend.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    @ParameterizedTest
    @CsvSource({
            "127.0.0.1, 127.0.0.1",
            "' 203.113.0.9 ', 203.113.0.9",
            "0:0:0:0:0:0:0:1, 0:0:0:0:0:0:0:1",
            "::1, ::1",
            "[2001:db8::1], 2001:db8::1",
            "fe80::1%eth0, fe80::1",
            "::ffff:192.168.1.1, ::ffff:192.168.1.1"
    })
    void keepsValidAddresses(String raw, String expected) {
        assertThat(ClientIpResolver.normalize(raw)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"unknown", "256.1.1.1", "1.2.3", "evil.com", "1.2.3.4; DROP TABLE", "<script>"})
    void rejectsGarbageThatWouldBreakInetColumn(String raw) {
        assertThat(ClientIpResolver.normalize(raw)).isNull();
    }
}
