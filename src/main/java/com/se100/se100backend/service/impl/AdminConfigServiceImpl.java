package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.config.AdminConfigResponse;
import com.se100.se100backend.dto.config.UpdateAdminConfigRequest;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.NotifyMethod;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.service.AdminConfigService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminConfigServiceImpl implements AdminConfigService {

    static final String ACTION_UPDATE_CONFIG = "UPDATE_CONFIG";
    private static final String TARGET_ENTITY = "SystemConfig";

    private final SystemConfigRepository systemConfigRepository;
    private final ServiceHourRepository serviceHourRepository;
    private final SystemLogService systemLogService;
    private final Clock clock;

    private Clock effectiveClock() {
        return clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminConfigResponse getConfig() {
        SystemConfig cfg = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .orElseGet(AdminConfigServiceImpl::defaultConfig);
        List<ServiceHour> hours = serviceHourRepository.findAllByOrderByDayOfWeekAsc();
        return toResponse(cfg, hours);
    }

    @Override
    @Transactional
    public AdminConfigResponse updateConfig(User admin, UpdateAdminConfigRequest request) {
        if (request.getOverdueMinutes() <= request.getBackupEscalationMinutes()) {
            throw new AppException(ErrorCode.CONFIG_INVALID,
                    "Mốc đánh dấu quá hạn phải lớn hơn mốc chuyển chuyên viên dự phòng");
        }

        Set<Integer> seenDays = new HashSet<>();
        for (UpdateAdminConfigRequest.ServiceHourInput h : request.getServiceHours()) {
            if (!seenDays.add(h.getDayOfWeek())) {
                throw new AppException(ErrorCode.CONFIG_INVALID, "Mỗi thứ trong tuần chỉ cấu hình tối đa một khung giờ");
            }
            if (!h.getCloseTime().isAfter(h.getOpenTime())) {
                throw new AppException(ErrorCode.CONFIG_INVALID,
                        "Giờ đóng cửa phải sau giờ mở cửa (Thứ " + (h.getDayOfWeek() == 7 ? "Chủ Nhật" : (h.getDayOfWeek() + 1)) + ")");
            }
        }

        SystemConfig cfg = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .orElseGet(() -> SystemConfig.builder().configId(SystemConfigRepository.CONFIG_ID).build());

        cfg.setUnitName(StringUtils.hasText(request.getUnitName()) ? request.getUnitName().trim() : null);
        cfg.setEmergencyPhone(StringUtils.hasText(request.getEmergencyPhone()) ? request.getEmergencyPhone().trim() : null);
        cfg.setNotiMethod(request.getNotiMethod());
        cfg.setSessionDurationMinutes(request.getSessionDurationMinutes());
        cfg.setBackupEscalationMinutes(request.getBackupEscalationMinutes());
        cfg.setOverdueMinutes(request.getOverdueMinutes());
        cfg.setContactResponseDeadlineMinutes(request.getContactResponseDeadlineMinutes());
        cfg.setMinAggregationThreshold(request.getMinAggregationThreshold());
        cfg.setUpdatedBy(admin);
        cfg.setUpdatedAt(LocalDateTime.now(effectiveClock()));

        SystemConfig savedConfig = systemConfigRepository.saveAndFlush(cfg);

        // ex_hours_no_overlap: xóa & flush toàn bộ khung giờ cũ trước khi chèn bộ khung giờ mới
        serviceHourRepository.deleteAllInBatch();
        serviceHourRepository.flush();

        List<ServiceHour> toSave = request.getServiceHours().stream()
                .sorted(Comparator.comparing(UpdateAdminConfigRequest.ServiceHourInput::getDayOfWeek))
                .map(h -> ServiceHour.builder()
                        .dayOfWeek(h.getDayOfWeek())
                        .openTime(h.getOpenTime())
                        .closeTime(h.getCloseTime())
                        .build())
                .toList();
        List<ServiceHour> savedHours = serviceHourRepository.saveAllAndFlush(toSave);

        systemLogService.log(admin, ACTION_UPDATE_CONFIG, TARGET_ENTITY, SystemConfigRepository.CONFIG_ID,
                LogResult.SUCCESS,
                "sla=" + savedConfig.getBackupEscalationMinutes() + "/" + savedConfig.getOverdueMinutes()
                        + "m, days=" + savedHours.size());
        return toResponse(savedConfig, savedHours);
    }

    private static SystemConfig defaultConfig() {
        return SystemConfig.builder()
                .configId(SystemConfigRepository.CONFIG_ID)
                .notiMethod(NotifyMethod.PUSH)
                .sessionDurationMinutes(50)
                .backupEscalationMinutes(3)
                .overdueMinutes(8)
                .contactResponseDeadlineMinutes(15)
                .minAggregationThreshold(5)
                .build();
    }

    private static AdminConfigResponse toResponse(SystemConfig cfg, List<ServiceHour> hours) {
        return AdminConfigResponse.builder()
                .config(AdminConfigResponse.SystemConfigDto.builder()
                        .configId(cfg.getConfigId())
                        .unitName(cfg.getUnitName())
                        .emergencyPhone(cfg.getEmergencyPhone())
                        .notiMethod(cfg.getNotiMethod())
                        .sessionDurationMinutes(cfg.getSessionDurationMinutes())
                        .backupEscalationMinutes(cfg.getBackupEscalationMinutes())
                        .overdueMinutes(cfg.getOverdueMinutes())
                        .contactResponseDeadlineMinutes(cfg.getContactResponseDeadlineMinutes())
                        .minAggregationThreshold(cfg.getMinAggregationThreshold())
                        .updatedAt(cfg.getUpdatedAt())
                        .build())
                .serviceHours(hours.stream().map(h -> AdminConfigResponse.ServiceHourDto.builder()
                        .serviceHourId(h.getServiceHourId())
                        .dayOfWeek(h.getDayOfWeek())
                        .openTime(h.getOpenTime())
                        .closeTime(h.getCloseTime())
                        .build()).toList())
                .build();
    }
}
