package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.config.PublicHotlineResponse;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicConfigControllerTest {

    @Test
    void emergencyHotline_formatsConsecutiveServiceHours() {
        SystemConfigRepository configRepo = mock(SystemConfigRepository.class);
        ServiceHourRepository serviceHourRepo = mock(ServiceHourRepository.class);

        when(configRepo.findById(SystemConfigRepository.CONFIG_ID)).thenReturn(Optional.of(
                SystemConfig.builder().unitName("Đơn vị TVTL").emergencyPhone("0900000115").build()));
        when(serviceHourRepo.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of(
                ServiceHour.builder().dayOfWeek(1).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(17, 0)).build(),
                ServiceHour.builder().dayOfWeek(2).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(17, 0)).build(),
                ServiceHour.builder().dayOfWeek(3).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(17, 0)).build(),
                ServiceHour.builder().dayOfWeek(4).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(17, 0)).build(),
                ServiceHour.builder().dayOfWeek(5).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(17, 0)).build(),
                ServiceHour.builder().dayOfWeek(6).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(11, 30)).build()
        ));

        PublicConfigController controller = new PublicConfigController(configRepo, serviceHourRepo);
        ResponseEntity<ApiResponse<PublicHotlineResponse>> resp = controller.emergencyHotline();

        assertThat(resp.getBody()).isNotNull();
        PublicHotlineResponse data = resp.getBody().getData();
        assertThat(data.getUnitName()).isEqualTo("Đơn vị TVTL");
        assertThat(data.getEmergencyPhone()).isEqualTo("0900000115");
        assertThat(data.getFallbackEmergencyPhone()).isEqualTo("115");
        assertThat(data.getServiceHoursDisplay()).isEqualTo("Thứ 2 – Thứ 6: 08:00–17:00 · Thứ 7: 08:00–11:30");
    }

    @Test
    void emergencyHotline_fallsBackWhenServiceHoursEmpty() {
        SystemConfigRepository configRepo = mock(SystemConfigRepository.class);
        ServiceHourRepository serviceHourRepo = mock(ServiceHourRepository.class);

        when(configRepo.findById(SystemConfigRepository.CONFIG_ID)).thenReturn(Optional.empty());
        when(serviceHourRepo.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of());

        PublicConfigController controller = new PublicConfigController(configRepo, serviceHourRepo);
        PublicHotlineResponse data = controller.emergencyHotline().getBody().getData();

        assertThat(data.getServiceHoursDisplay()).isEqualTo("Thứ 2 – Thứ 6: 08:00–17:00");
    }
}
