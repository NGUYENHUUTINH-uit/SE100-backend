package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.shift.CurrentShiftResponse;
import com.se100.se100backend.dto.shift.DutyShiftViewResponse;
import com.se100.se100backend.dto.shift.MyDutyShiftResponse;
import com.se100.se100backend.dto.shift.UpsertDutyShiftRequest;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.DutyShift;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.DutyShiftRepository;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.DutyShiftService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DutyShiftServiceImpl implements DutyShiftService {

    static final String ACTION_UPSERT_SHIFT = "UPSERT_SHIFT";
    static final String ACTION_DELETE_SHIFT = "DELETE_SHIFT";
    private static final String TARGET_ENTITY = "DutyShift";
    private static final int MAX_RANGE_DAYS = 62;
    private static final Set<UserRole> ALLOWED_ESCALATION_ROLES = Set.of(UserRole.ADMIN, UserRole.COUNSELOR);

    private final DutyShiftRepository dutyShiftRepository;
    private final CounselorRepository counselorRepository;
    private final UserRepository userRepository;
    private final ServiceHourRepository serviceHourRepository;
    private final SystemLogService systemLogService;
    private final Clock clock;

    private Clock effectiveClock() {
        return clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DutyShiftViewResponse> listShifts(LocalDate from, LocalDate to) {
        LocalDate start = from != null ? from : LocalDate.now(effectiveClock());
        LocalDate end = to != null ? to : start.plusDays(6);
        validateRange(start, end);
        return dutyShiftRepository.findInDateRange(start, end).stream()
                .map(DutyShiftServiceImpl::toView)
                .toList();
    }

    @Override
    @Transactional
    public DutyShiftViewResponse upsertShift(User admin, UpsertDutyShiftRequest request) {
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new AppException(ErrorCode.SHIFT_INVALID, "Giờ kết thúc phải sau giờ bắt đầu");
        }
        if (request.getPrimaryCounselorId().equals(request.getBackupCounselorId())) {
            throw new AppException(ErrorCode.SHIFT_INVALID, "Chuyên viên dự phòng phải khác chuyên viên trực chính");
        }
        // B14: không cho tạo ca vào ngày đơn vị không phục vụ (vd. Chủ nhật)
        List<ServiceHour> serviceHours = serviceHourRepository.findAllByOrderByDayOfWeekAsc();
        int shiftDay = request.getShiftDate().getDayOfWeek().getValue();
        if (serviceHours != null && !serviceHours.isEmpty()
                && serviceHours.stream().noneMatch(h -> h.getDayOfWeek().equals(shiftDay))) {
            throw new AppException(ErrorCode.SHIFT_INVALID, "Ngày trực không nằm trong ngày phục vụ đã cấu hình");
        }

        Counselor primary = loadActiveCounselor(request.getPrimaryCounselorId(), "trực chính");
        Counselor backup = loadActiveCounselor(request.getBackupCounselorId(), "dự phòng");
        User escalationContact = resolveEscalationContact(admin, request.getEscalationContactId());

        LocalDateTime start = request.getShiftDate().atTime(request.getStartTime());
        LocalDateTime end = request.getShiftDate().atTime(request.getEndTime());
        LocalDateTime now = LocalDateTime.now(effectiveClock());

        DutyShift entity;
        if (request.getShiftId() != null) {
            entity = dutyShiftRepository.findByIdWithDetails(request.getShiftId())
                    .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));
            if (!entity.getEndTime().isAfter(now)) {
                throw new AppException(ErrorCode.SHIFT_INVALID, "Không thể sửa ca trực đã kết thúc");
            }
        } else {
            if (!end.isAfter(now)) {
                throw new AppException(ErrorCode.SHIFT_INVALID, "Không thể tạo ca trực hoàn toàn trong quá khứ");
            }
            entity = new DutyShift();
        }

        if (dutyShiftRepository.existsOverlap(start, end, request.getShiftId())) {
            throw new AppException(ErrorCode.SHIFT_OVERLAP);
        }

        entity.setShiftDate(request.getShiftDate());
        entity.setStartTime(start);
        entity.setEndTime(end);
        entity.setPrimaryCounselor(primary);
        entity.setBackupCounselor(backup);
        entity.setEscalationContact(escalationContact);

        DutyShift saved;
        try {
            saved = dutyShiftRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            // Chặn xung đột ex_shift_no_overlap từ 2 admin lưu cùng lúc
            throw new AppException(ErrorCode.SHIFT_OVERLAP);
        }

        systemLogService.log(admin, ACTION_UPSERT_SHIFT, TARGET_ENTITY, saved.getShiftId(), LogResult.SUCCESS,
                request.getShiftDate() + " " + request.getStartTime() + "-" + request.getEndTime()
                        + " | primary=" + primary.getCounselorId() + ", backup=" + backup.getCounselorId());
        return toView(saved);
    }

    @Override
    @Transactional
    public void deleteShift(User admin, Integer shiftId) {
        DutyShift shift = dutyShiftRepository.findByIdWithDetails(shiftId)
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(effectiveClock());
        if (!shift.getEndTime().isAfter(now)) {
            throw new AppException(ErrorCode.SHIFT_INVALID, "Không thể xóa ca trực đã kết thúc");
        }
        try {
            dutyShiftRepository.delete(shift);
            dutyShiftRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(ErrorCode.DATA_CONFLICT, "Ca trực đã gắn với sự kiện SOS nên không thể xóa");
        }
        systemLogService.log(admin, ACTION_DELETE_SHIFT, TARGET_ENTITY, shiftId, LogResult.SUCCESS,
                "Xóa ca " + shift.getShiftDate() + " " + shift.getStartTime().toLocalTime() + "-" + shift.getEndTime().toLocalTime());
    }

    @Override
    @Transactional(readOnly = true)
    public List<DutyShiftViewResponse.CounselorRef> listActiveCounselors() {
        return counselorRepository.findAllByUserStatusOrderByFullName(UserStatus.ACTIVE).stream()
                .map(c -> DutyShiftViewResponse.CounselorRef.builder()
                        .counselorId(c.getCounselorId())
                        .fullName(c.getFullName())
                        .internalPhone(c.getInternalPhone())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MyDutyShiftResponse> listMyShifts(User counselorUser, LocalDate from, LocalDate to) {
        LocalDate start = from != null ? from : LocalDate.now(effectiveClock());
        LocalDate end = to != null ? to : start.plusDays(14);
        validateRange(start, end);
        Integer myId = counselorUser.getUserId();
        return dutyShiftRepository.findForCounselorInDateRange(myId, start, end).stream()
                .map(s -> MyDutyShiftResponse.builder()
                        .shiftId(s.getShiftId())
                        .shiftDate(s.getShiftDate())
                        .startTime(s.getStartTime())
                        .endTime(s.getEndTime())
                        .role(Objects.equals(s.getPrimaryCounselor().getCounselorId(), myId) ? "PRIMARY" : "BACKUP")
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CurrentShiftResponse getCurrentShift(User counselorUser) {
        LocalDateTime now = LocalDateTime.now(effectiveClock());
        boolean withinServiceHours = isWithinServiceHours(now);
        List<DutyShift> covering = dutyShiftRepository.findCovering(now);
        if (covering.isEmpty()) {
            return CurrentShiftResponse.builder()
                    .shift(null)
                    .primary(null)
                    .backup(null)
                    .myRole("OFF_DUTY")
                    .withinServiceHours(withinServiceHours)
                    .build();
        }
        DutyShift current = covering.getFirst();
        DutyShiftViewResponse view = toView(current);
        Integer myId = counselorUser.getUserId();
        String myRole = Objects.equals(current.getPrimaryCounselor().getCounselorId(), myId)
                ? "PRIMARY"
                : Objects.equals(current.getBackupCounselor().getCounselorId(), myId)
                ? "BACKUP"
                : "OFF_DUTY";
        return CurrentShiftResponse.builder()
                .shift(view)
                .primary(view.getPrimary())
                .backup(view.getBackup())
                .myRole(myRole)
                .withinServiceHours(withinServiceHours)
                .build();
    }

    private Counselor loadActiveCounselor(Integer counselorId, String roleLabel) {
        Counselor c = counselorRepository.findById(counselorId)
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_INVALID, "Không tìm thấy chuyên viên " + roleLabel));
        if (c.getUser() == null || !c.getUser().isActive() || c.getUser().getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.SHIFT_INVALID, "Chuyên viên " + roleLabel + " hiện không ở trạng thái hoạt động");
        }
        return c;
    }

    private User resolveEscalationContact(User admin, Integer escalationContactId) {
        if (escalationContactId == null) {
            return admin != null ? userRepository.findById(admin.getUserId()).orElse(admin) : null;
        }
        User contact = userRepository.findById(escalationContactId)
                .filter(User::isActive)
                .filter(u -> ALLOWED_ESCALATION_ROLES.contains(u.getRole()))
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_INVALID,
                        "Người nhận leo thang phải là Quản trị viên hoặc Chuyên viên đang hoạt động"));
        return contact;
    }

    private boolean isWithinServiceHours(LocalDateTime moment) {
        List<ServiceHour> hours = serviceHourRepository.findAllByOrderByDayOfWeekAsc();
        if (hours == null || hours.isEmpty()) {
            return true;
        }
        int day = moment.getDayOfWeek().getValue();
        LocalTime time = moment.toLocalTime();
        return hours.stream().anyMatch(h ->
                h.getDayOfWeek().equals(day)
                        && !time.isBefore(h.getOpenTime())
                        && !time.isAfter(h.getCloseTime()));
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Khoảng thời gian ca trực không hợp lệ (tối đa 62 ngày)");
        }
    }

    private static DutyShiftViewResponse toView(DutyShift s) {
        Counselor p = s.getPrimaryCounselor();
        Counselor b = s.getBackupCounselor();
        User esc = s.getEscalationContact();
        return DutyShiftViewResponse.builder()
                .shiftId(s.getShiftId())
                .shiftDate(s.getShiftDate())
                .startTime(s.getStartTime())
                .endTime(s.getEndTime())
                .primaryCounselorId(p.getCounselorId())
                .backupCounselorId(b.getCounselorId())
                .escalationContactId(esc != null ? esc.getUserId() : null)
                .primaryInactive(p.getUser() == null || !p.getUser().isActive())
                .backupInactive(b.getUser() == null || !b.getUser().isActive())
                .createdAt(s.getCreatedAt())
                .primary(DutyShiftViewResponse.CounselorRef.builder()
                        .counselorId(p.getCounselorId())
                        .fullName(p.getFullName())
                        .internalPhone(p.getInternalPhone())
                        .build())
                .backup(DutyShiftViewResponse.CounselorRef.builder()
                        .counselorId(b.getCounselorId())
                        .fullName(b.getFullName())
                        .internalPhone(b.getInternalPhone())
                        .build())
                .escalationContact(esc == null ? null : DutyShiftViewResponse.EscalationContactRef.builder()
                        .userId(esc.getUserId())
                        .username(esc.getUsername())
                        .role(esc.getRole())
                        .build())
                .build();
    }
}
