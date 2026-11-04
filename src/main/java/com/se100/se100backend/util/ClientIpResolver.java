package com.se100.se100backend.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.regex.Pattern;

public final class ClientIpResolver {

    private static final int MAX_LENGTH = 45; // Độ dài tối đa của địa chỉ IPv6
    private static final Pattern IPV4 = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]{2,45}$");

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

        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = StringUtils.hasText(forwarded) ? normalize(forwarded.split(",")[0]) : null;
        return ip != null ? ip : normalize(request.getRemoteAddr());
    }

    /**
     * Cột System_Logs.IPAddress kiểu inet: chuỗi không phải IP hợp lệ làm hỏng lệnh ghi log,
     * nên trả null thay vì ghi giá trị rác. Bỏ dấu [] và zone id (fe80::1%eth0) mà inet không nhận.
     */
    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String ip = raw.trim();
        if (ip.startsWith("[") && ip.endsWith("]")) {
            ip = ip.substring(1, ip.length() - 1);
        }
        int zone = ip.indexOf('%');
        if (zone >= 0) {
            ip = ip.substring(0, zone);
        }
        if (ip.isEmpty() || ip.length() > MAX_LENGTH) {
            return null;
        }
        if (IPV4.matcher(ip).matches()) {
            return ip;
        }
        return ip.contains(":") && IPV6.matcher(ip).matches() ? ip : null;
    }
}
