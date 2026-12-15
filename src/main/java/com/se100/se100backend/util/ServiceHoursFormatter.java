package com.se100.se100backend.util;

import com.se100.se100backend.entity.ServiceHour;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Chuẩn hóa hiển thị khung giờ phục vụ và tìm ca mở cửa tiếp theo cho thông báo ngoài giờ.
 */
public final class ServiceHoursFormatter {

    public static final String DEFAULT_SERVICE_HOURS_DISPLAY = "Thứ 2 – Thứ 6: 08:00–17:00";
    private static final DateTimeFormatter HOUR_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM");

    private ServiceHoursFormatter() {}

    public static String formatServiceHours(List<ServiceHour> hours) {
        if (hours == null || hours.isEmpty()) {
            return DEFAULT_SERVICE_HOURS_DISPLAY;
        }
        List<ServiceHour> valid = hours.stream()
                .filter(h -> h.getDayOfWeek() != null && h.getOpenTime() != null && h.getCloseTime() != null)
                .toList();
        if (valid.isEmpty()) {
            return DEFAULT_SERVICE_HOURS_DISPLAY;
        }

        List<String> groups = new ArrayList<>();
        int startDay = valid.get(0).getDayOfWeek();
        int endDay = startDay;
        LocalTime open = valid.get(0).getOpenTime();
        LocalTime close = valid.get(0).getCloseTime();

        for (int i = 1; i < valid.size(); i++) {
            ServiceHour current = valid.get(i);
            int d = current.getDayOfWeek();
            if (d == endDay + 1 && open.equals(current.getOpenTime()) && close.equals(current.getCloseTime())) {
                endDay = d;
            } else {
                groups.add(formatGroup(startDay, endDay, open, close));
                startDay = d;
                endDay = d;
                open = current.getOpenTime();
                close = current.getCloseTime();
            }
        }
        groups.add(formatGroup(startDay, endDay, open, close));
        return String.join(" · ", groups);
    }

    /**
     * Tìm cửa sổ mở cửa gần nhất tính từ thời điểm hiện tại (quét tối đa 7 ngày tới).
     */
    public static String resolveNextServiceWindow(List<ServiceHour> hours, LocalDateTime now) {
        if (hours == null || hours.isEmpty() || now == null) {
            return null;
        }
        LocalDate baseDate = now.toLocalDate();
        LocalTime baseTime = now.toLocalTime();
        for (int offset = 0; offset <= 7; offset++) {
            LocalDate candidate = baseDate.plusDays(offset);
            int dow = candidate.getDayOfWeek().getValue();
            ServiceHour matched = hours.stream()
                    .filter(h -> Integer.valueOf(dow).equals(h.getDayOfWeek()) && h.getOpenTime() != null)
                    .findFirst()
                    .orElse(null);
            if (matched == null) {
                continue;
            }
            if (offset == 0 && !matched.getOpenTime().isAfter(baseTime)) {
                continue;
            }
            String openStr = matched.getOpenTime().format(HOUR_FMT);
            if (offset == 0) {
                return openStr + " hôm nay";
            }
            if (offset == 1) {
                return openStr + " ngày mai (" + dayLabel(dow) + ")";
            }
            return openStr + " " + dayLabel(dow) + " (" + candidate.format(DATE_FMT) + ")";
        }
        return null;
    }

    private static String formatGroup(int startDay, int endDay, LocalTime open, LocalTime close) {
        String days = startDay == endDay
                ? dayLabel(startDay)
                : dayLabel(startDay) + " – " + dayLabel(endDay);
        return days + ": " + open.format(HOUR_FMT) + "–" + close.format(HOUR_FMT);
    }

    private static String dayLabel(int dayOfWeek) {
        return dayOfWeek == 7 ? "Chủ nhật" : "Thứ " + (dayOfWeek + 1);
    }
}
