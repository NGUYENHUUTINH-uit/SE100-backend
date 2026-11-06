package com.se100.se100backend.util;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Chuẩn hoá số điện thoại về dạng E.164 (+84...),
 * để "0912 345 678", "84912345678" và "+84912345678" là cùng một tài khoản.
 * Đồng thời kiểm tra chặt chẽ số di động Việt Nam đúng 10 chữ số (đầu 03, 05, 07, 08, 09).
 */
public final class PhoneNumberNormalizer {

    private static final Pattern VIETNAM_MOBILE_E164 = Pattern.compile("^\\+84(3|5|7|8|9)\\d{8}$");
    private static final Pattern GENERAL_E164 = Pattern.compile("^\\+[1-9]\\d{8,14}$");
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

        if (phone.startsWith(VIETNAM_PREFIX)) {
            return VIETNAM_MOBILE_E164.matcher(phone).matches() ? Optional.of(phone) : Optional.empty();
        }
        return GENERAL_E164.matcher(phone).matches() ? Optional.of(phone) : Optional.empty();
    }
}
