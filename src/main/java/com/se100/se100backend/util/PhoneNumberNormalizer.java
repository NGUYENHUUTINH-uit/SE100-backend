package com.se100.se100backend.util;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Chuẩn hoá số điện thoại về dạng E.164 (+84...) - cùng định dạng Firebase Phone Auth trả về,
 * để "0912 345 678", "84912345678" và "+84912345678" là cùng một tài khoản.
 */
public final class PhoneNumberNormalizer {

    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{8,14}$");
    private static final String VIETNAM_PREFIX = "+84";

    private PhoneNumberNormalizer() {
    }

    public static Optional<String> normalize(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String phone = input.replaceAll("[\\s.()-]", "");
        if (phone.startsWith("00")) {
            phone = "+" + phone.substring(2);
        } else if (phone.startsWith("0")) {
            phone = VIETNAM_PREFIX + phone.substring(1);
        } else if (phone.startsWith("84")) {
            phone = "+" + phone;
        }
        return E164.matcher(phone).matches() ? Optional.of(phone) : Optional.empty();
    }
}
