package com.se100.se100backend.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public final class ClientIpResolver {

    private static final int MAX_LENGTH = 45; // Độ dài tối đa của địa chỉ IPv6

    private ClientIpResolver() {
    }

    /**
     * Lấy IP client của request hiện tại, ưu tiên X-Forwarded-For khi chạy sau proxy.
     * Chỉ dùng để ghi nhật ký: header này do client gửi nên có thể bị giả mạo.
     */
    public static String currentIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();

        String ip = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(ip)) {
            ip = ip.split(",")[0].trim();
        } else {
            ip = request.getRemoteAddr();
        }
        return ip != null && ip.length() > MAX_LENGTH ? ip.substring(0, MAX_LENGTH) : ip;
    }
}
