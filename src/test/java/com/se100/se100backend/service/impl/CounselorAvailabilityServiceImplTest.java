package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.availability.AvailabilitySlotResponse;
import com.se100.se100backend.dto.availability.CreateAvailabilityRequest;
import com.se100.se100backend.dto.availability.ScheduleConfigResponse;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.CounselorAvailability;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorAvailabilityRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CounselorAvailabilityServiceImplTest {

    private CounselorAvailabilityRepository availabilityRepository;
    private SystemConfigRepository configRepository;
    private ServiceHourRepository serviceHourRepository;
    private CounselorAvailabilityServiceImpl service;
    private final User counselor = User.builder().userId(7).build();
    private final LocalDate tomorrow = LocalDate.now().plusDays(1);

    @BeforeEach
    void setUp() {
        availabilityRepository = mock(CounselorAvailabilityRepository.class);
        configRepository = mock(SystemConfigRepository.class);
        serviceHourRepository = mock(ServiceHourRepository.class);
        CounselorRepository counselorRepository = mock(CounselorRepository.class);
        service = new CounselorAvailabilityServiceImpl(availabilityRepository, counselorRepository, configRepository,
                serviceHourRepository, mock(SystemLogService.class));
        when(counselorRepository.getReferenceById(7)).thenReturn(Counselor.builder().counselorId(7).build());
        when(configRepository.findById(1)).thenReturn(Optional.of(SystemConfig.builder().sessionDurationMinutes(50).build()));
        AtomicInteger ids = new AtomicInteger(100);
        when(availabilityRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> {
            List<CounselorAvailability> slots = inv.getArgument(0);
            slots.forEach(s -> s.setAvailabilityId(ids.incrementAndGet()));
            return slots;
        });
    }

    private CreateAvailabilityRequest window(String from, String to) {
        return CreateAvailabilityRequest.builder()
                .startTime(tomorrow.atTime(LocalTime.parse(from)))
                .endTime(tomorrow.atTime(LocalTime.parse(to)))
                .location(" Phòng A1.204 ").build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
    }

    @Test
    void createSlots_splitsWindowIntoSessionsAndDropsLeftover() {
        // 08:00 - 11:30 = 210 phút -> 4 suất 50 phút, 10 phút dư bị bỏ
        List<AvailabilitySlotResponse> slots = service.createSlots(counselor, window("08:00", "11:30"));

        assertThat(slots).extracting(s -> s.getStartTime().toLocalTime().toString())
                .containsExactly("08:00", "08:50", "09:40", "10:30");
        assertThat(slots.getLast().getEndTime().toLocalTime()).isEqualTo(LocalTime.of(11, 20));
        assertThat(slots).allSatisfy(s -> {
            assertThat(s.getLocation()).isEqualTo("Phòng A1.204");
            assertThat(s.isBooked()).isFalse();
        });
        verify(availabilityRepository).existsOverlap(7, tomorrow.atTime(8, 0), tomorrow.atTime(11, 20));
    }

    @Test
    void createSlots_usesConfiguredSessionDuration() {
        when(configRepository.findById(1)).thenReturn(Optional.of(SystemConfig.builder().sessionDurationMinutes(30).build()));

        assertThat(service.createSlots(counselor, window("08:00", "09:00"))).hasSize(2);
    }

    @Test
    void createSlots_rejectsInvalidWindows() {
        assertError(() -> service.createSlots(counselor, window("10:00", "09:00")), ErrorCode.APPOINTMENT_TIME_INVALID);
        assertError(() -> service.createSlots(counselor, window("08:00", "08:30")), ErrorCode.APPOINTMENT_TIME_INVALID);
        assertError(() -> service.createSlots(counselor, CreateAvailabilityRequest.builder()
                .startTime(tomorrow.atTime(20, 0)).endTime(tomorrow.plusDays(1).atTime(9, 0)).build()), ErrorCode.APPOINTMENT_TIME_INVALID);
        assertError(() -> service.createSlots(counselor, CreateAvailabilityRequest.builder()
                .startTime(LocalDateTime.now().minusHours(1)).endTime(LocalDateTime.now().plusHours(2)).build()), ErrorCode.APPOINTMENT_TIME_INVALID);
        verify(availabilityRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void createSlots_rejectsOverlapIncludingConcurrentRequests() {
        when(availabilityRepository.existsOverlap(any(), any(), any())).thenReturn(true);
        assertError(() -> service.createSlots(counselor, window("08:00", "10:00")), ErrorCode.AVAILABILITY_OVERLAP);

        when(availabilityRepository.existsOverlap(any(), any(), any())).thenReturn(false);
        when(availabilityRepository.saveAllAndFlush(anyList())).thenThrow(new DataIntegrityViolationException("ex_avail_no_overlap"));
        assertError(() -> service.createSlots(counselor, window("08:00", "10:00")), ErrorCode.AVAILABILITY_OVERLAP);
    }

    @Test
    void listSlots_marksBookedSlots() {
        CounselorAvailability a = CounselorAvailability.builder().availabilityId(1).startTime(tomorrow.atTime(8, 0)).endTime(tomorrow.atTime(8, 50)).build();
        CounselorAvailability b = CounselorAvailability.builder().availabilityId(2).startTime(tomorrow.atTime(8, 50)).endTime(tomorrow.atTime(9, 40)).build();
        when(availabilityRepository.findActiveInRange(eq(7), any(), any())).thenReturn(List.of(a, b));
        when(availabilityRepository.findBookedIds(List.of(1, 2))).thenReturn(List.of(2));

        assertThat(service.listSlots(counselor, null, null)).extracting(AvailabilitySlotResponse::isBooked).containsExactly(false, true);
    }

    @Test
    void listSlots_rejectsTooLongRange() {
        LocalDateTime from = LocalDateTime.now();
        assertError(() -> service.listSlots(counselor, from, from.plusDays(90)), ErrorCode.INVALID_REQUEST);
    }

    private CounselorAvailability ownedSlot(int counselorId) {
        CounselorAvailability slot = CounselorAvailability.builder().availabilityId(5)
                .counselor(Counselor.builder().counselorId(counselorId).build()).build();
        when(availabilityRepository.findById(5)).thenReturn(Optional.of(slot));
        return slot;
    }

    @Test
    void deleteSlot_softDeletesUnbookedOwnSlot() {
        CounselorAvailability slot = ownedSlot(7);
        when(availabilityRepository.findBookedIds(List.of(5))).thenReturn(List.of());

        service.deleteSlot(counselor, 5);

        assertThat(slot.getDeletedAt()).isNotNull();
    }

    @Test
    void deleteSlot_rejectsBookedOrForeignSlot() {
        ownedSlot(7);
        when(availabilityRepository.findBookedIds(List.of(5))).thenReturn(List.of(5));
        assertError(() -> service.deleteSlot(counselor, 5), ErrorCode.SLOT_ALREADY_BOOKED);

        ownedSlot(99);
        assertError(() -> service.deleteSlot(counselor, 5), ErrorCode.AVAILABILITY_NOT_FOUND);
    }

    @Test
    void getScheduleConfig_returnsConfiguredDurationAndServiceHours() {
        when(serviceHourRepository.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of(
                ServiceHour.builder().serviceHourId(1).dayOfWeek(1).openTime(LocalTime.of(7, 30)).closeTime(LocalTime.of(17, 30)).build(),
                ServiceHour.builder().serviceHourId(6).dayOfWeek(6).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(12, 0)).build()
        ));

        ScheduleConfigResponse cfg = service.getScheduleConfig();

        assertThat(cfg.getSessionDurationMinutes()).isEqualTo(50);
        assertThat(cfg.getServiceHours()).hasSize(2);
        assertThat(cfg.getServiceHours().get(0).getDayOfWeek()).isEqualTo(1);
    }
}
