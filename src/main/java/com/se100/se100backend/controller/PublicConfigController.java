package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.config.PublicHotlineResponse;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.util.ServiceHoursFormatter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
@Tag(name = "Công khai - Đường dây nóng", description = "Cung cấp đường dây nóng khẩn cấp của đơn vị cho ứng dụng di động")
public class PublicConfigController {

    private static final String DEFAULT_UNIT_NAME = "Phòng Tư vấn Tâm lý Sinh viên";
    private static final String NATIONAL_FALLBACK_PHONE = "115";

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
        return ServiceHoursFormatter.formatServiceHours(hours);
    }
}
