package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.config.PublicHotlineResponse;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
@Tag(name = "Công khai - Đường dây nóng", description = "Cung cấp đường dây nóng khẩn cấp của đơn vị cho ứng dụng di động")
public class PublicConfigController {

    private static final String DEFAULT_UNIT_NAME = "Phòng Tư vấn Tâm lý Sinh viên";
    private static final String NATIONAL_FALLBACK_PHONE = "115";
    private static final String DEFAULT_SERVICE_HOURS_DISPLAY = "Thứ 2 – Thứ 6: 08:00–17:00";
    private static final DateTimeFormatter HOUR_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final SystemConfigRepository systemConfigRepository;
    private final ServiceHourRepository serviceHourRepository;

    @Operation(summary = "Lấy đường dây nóng khẩn cấp và khung giờ phục vụ của trường (không cần đăng nhập)")
    @GetMapping("/emergency-hotline")
    public ResponseEntity<ApiResponse<PublicHotlineResponse>> emergencyHotline() {
        SystemConfig cfg = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID).orElse(null);
        String unitName = (cfg != null && StringUtils.hasText(cfg.getUnitName()))
                ? cfg.getUnitName().trim()
                : DEFAULT_UNIT_NAME;
        String emergencyPhone = (cfg != null && StringUtils.hasText(cfg.getEmergencyPhone()))
                ? cfg.getEmergencyPhone().trim()
                : null;
        String serviceHoursDisplay = formatServiceHours(serviceHourRepository.findAllByOrderByDayOfWeekAsc());
        return ResponseEntity.ok(ApiResponse.success(PublicHotlineResponse.builder()
                .unitName(unitName)
                .emergencyPhone(emergencyPhone)
                .fallbackEmergencyPhone(NATIONAL_FALLBACK_PHONE)
                .serviceHoursDisplay(serviceHoursDisplay)
                .build()));
    }

    static String formatServiceHours(List<ServiceHour> hours) {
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
