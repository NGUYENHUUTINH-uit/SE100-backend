package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.config.AdminConfigResponse;
import com.se100.se100backend.dto.config.UpdateAdminConfigRequest;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.NotifyMethod;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminConfigServiceImplTest {

    private SystemConfigRepository systemConfigRepository;
    private ServiceHourRepository serviceHourRepository;
    private SystemLogService systemLogService;
    private AdminConfigServiceImpl service;
    private final User admin = User.builder().userId(1).role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();

    @BeforeEach
    void setUp() {
        systemConfigRepository = mock(SystemConfigRepository.class);
        serviceHourRepository = mock(ServiceHourRepository.class);
        systemLogService = mock(SystemLogService.class);
        Clock clock = Clock.fixed(
                ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, TimeConfig.DEFAULT_ZONE).toInstant(),
                TimeConfig.DEFAULT_ZONE);
        service = new AdminConfigServiceImpl(systemConfigRepository, serviceHourRepository, systemLogService, clock);
    }

    @Test
    void getConfig_returnsDefaultsIfRowMissing() {
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)).thenReturn(Optional.empty());
        when(serviceHourRepository.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of());

        AdminConfigResponse res = service.getConfig();

        assertThat(res.getConfig().getBackupEscalationMinutes()).isEqualTo(3);
        assertThat(res.getConfig().getOverdueMinutes()).isEqualTo(8);
        assertThat(res.getConfig().getMinAggregationThreshold()).isEqualTo(5);
    }

    @Test
    void updateConfig_rejectsOverdueNotGreaterThanBackup_andDuplicateDay() {
        UpdateAdminConfigRequest badSla = UpdateAdminConfigRequest.builder()
                .notiMethod(NotifyMethod.PUSH)
                .sessionDurationMinutes(50)
                .backupEscalationMinutes(5)
                .overdueMinutes(5)
                .contactResponseDeadlineMinutes(15)
                .minAggregationThreshold(5)
                .serviceHours(List.of())
                .build();

        assertThatThrownBy(() -> service.updateConfig(admin, badSla))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFIG_INVALID);

        UpdateAdminConfigRequest dupDay = UpdateAdminConfigRequest.builder()
                .notiMethod(NotifyMethod.PUSH)
                .sessionDurationMinutes(50)
                .backupEscalationMinutes(3)
                .overdueMinutes(8)
                .contactResponseDeadlineMinutes(15)
                .minAggregationThreshold(5)
                .serviceHours(List.of(
                        new UpdateAdminConfigRequest.ServiceHourInput(1, LocalTime.of(8, 0), LocalTime.of(12, 0)),
                        new UpdateAdminConfigRequest.ServiceHourInput(1, LocalTime.of(13, 0), LocalTime.of(17, 0))
                ))
                .build();

        assertThatThrownBy(() -> service.updateConfig(admin, dupDay))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFIG_INVALID);
    }

    @Test
    void updateConfig_deletesAndFlushesOldHoursBeforeInsertingNewOnes() {
        SystemConfig existing = SystemConfig.builder().configId(1).backupEscalationMinutes(3).overdueMinutes(8).build();
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(existing));
        when(systemConfigRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(serviceHourRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

        UpdateAdminConfigRequest req = UpdateAdminConfigRequest.builder()
                .unitName("Trung tâm Tư vấn UIT")
                .emergencyPhone("0283725200")
                .notiMethod(NotifyMethod.PUSH)
                .sessionDurationMinutes(50)
                .backupEscalationMinutes(3)
                .overdueMinutes(10)
                .contactResponseDeadlineMinutes(15)
                .minAggregationThreshold(5)
                .serviceHours(List.of(
                        new UpdateAdminConfigRequest.ServiceHourInput(2, LocalTime.of(8, 0), LocalTime.of(17, 0))
                ))
                .build();

        AdminConfigResponse res = service.updateConfig(admin, req);

        assertThat(res.getConfig().getEmergencyPhone()).isEqualTo("0283725200");
        assertThat(res.getServiceHours()).hasSize(1);
        InOrder order = inOrder(serviceHourRepository);
        order.verify(serviceHourRepository).deleteAllInBatch();
        order.verify(serviceHourRepository).flush();
        order.verify(serviceHourRepository).saveAllAndFlush(anyList());
        verify(systemLogService).log(eq(admin), eq(AdminConfigServiceImpl.ACTION_UPDATE_CONFIG),
                eq("SystemConfig"), eq(1), eq(LogResult.SUCCESS), anyString());
    }
}
