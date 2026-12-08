package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.PasswordPolicy;
import com.se100.se100backend.dto.admin.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.RequestAction;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.StudentConsent;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentAction;
import com.se100.se100backend.enums.ConsentScope;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.event.SosStatusUpdatedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.AdminUserService;
import com.se100.se100backend.service.RefreshTokenService;
import com.se100.se100backend.service.StaffPushService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminUserServiceImplTest {

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UserRepository userRepository;
    private CounselorRepository counselorRepository;
    private StudentRepository studentRepository;
    private DeviceTokenRepository deviceTokenRepository;
    private RefreshTokenService refreshTokenService;
    private SystemLogService systemLogService;
    private AdminUserServiceImpl service;

    private final User admin = User.builder().userId(1).username("admin").role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        studentRepository = mock(StudentRepository.class);
        deviceTokenRepository = mock(DeviceTokenRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        systemLogService = mock(SystemLogService.class);
        service = new AdminUserServiceImpl(userRepository, counselorRepository, studentRepository,
                mock(EmergencyContactRepository.class), deviceTokenRepository, refreshTokenService,
                systemLogService, passwordEncoder);
    }

    private User target(int id, UserRole role, UserStatus status) {
        User user = User.builder().userId(id).username("user" + id).passwordHash("old-hash")
                .role(role).status(status).build();
        when(userRepository.findById(id)).thenReturn(Optional.of(user));
        return user;
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(expected);
    }

    private UpdateAccountStatusRequest statusRequest(UserStatus status) {
        return UpdateAccountStatusRequest.builder().status(status).reason("Vi phạm quy định").build();
    }

    private final AccountActionRequest reason = AccountActionRequest.builder().reason("Theo yêu cầu").build();

    // ------------------------------------------------------------------ Tạo tài khoản nhân sự

    @Test
    void createStaff_counselorCreatesUserAndProfileWithTemporaryPassword() {
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setUserId(50);
            return user;
        });

        TemporaryPasswordResponse response = service.createStaffAccount(admin, CreateStaffAccountRequest.builder()
                .username(" cv.nguyen ").role(UserRole.COUNSELOR).fullName("Nguyễn Văn A").specialization("Lâm sàng").build());

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertThat(user.getValue().getUsername()).isEqualTo("cv.nguyen");
        assertThat(user.getValue().getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(passwordEncoder.matches(response.getTemporaryPassword(), user.getValue().getPasswordHash())).isTrue();
        assertThat(response.getTemporaryPassword()).matches(PasswordPolicy.REGEX);

        ArgumentCaptor<Counselor> counselor = ArgumentCaptor.forClass(Counselor.class);
        verify(counselorRepository).save(counselor.capture());
        assertThat(counselor.getValue().getUser()).isSameAs(user.getValue());
        assertThat(counselor.getValue().getFullName()).isEqualTo("Nguyễn Văn A");
        verify(systemLogService).log(eq(admin), eq(AdminUserServiceImpl.ACTION_CREATE_STAFF), eq("Users"), eq(50),
                eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void createStaff_adminHasNoCounselorProfile() {
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.createStaffAccount(admin, CreateStaffAccountRequest.builder().username("admin2").role(UserRole.ADMIN).build());

        verify(counselorRepository, never()).save(any());
    }

    @Test
    void createStaff_rejectsNonStaffRoleMissingNameAndDuplicates() {
        assertError(() -> service.createStaffAccount(admin, CreateStaffAccountRequest.builder()
                .username("sv01").role(UserRole.STUDENT).build()), ErrorCode.INVALID_STAFF_ROLE);
        assertError(() -> service.createStaffAccount(admin, CreateStaffAccountRequest.builder()
                .username("cv01").role(UserRole.COUNSELOR).fullName(" ").build()), ErrorCode.INVALID_REQUEST);

        when(userRepository.existsByUsername("cv01")).thenReturn(true);
        assertError(() -> service.createStaffAccount(admin, CreateStaffAccountRequest.builder()
                .username("cv01").role(UserRole.ADMIN).build()), ErrorCode.USER_EXISTED);

        when(userRepository.existsByUsername("cv02")).thenReturn(false);
        when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertError(() -> service.createStaffAccount(admin, CreateStaffAccountRequest.builder()
                .username("cv02").role(UserRole.ADMIN).build()), ErrorCode.USER_EXISTED);
    }

    // ------------------------------------------------------------------ Đổi trạng thái

    @ParameterizedTest
    @CsvSource({"PENDING,ACTIVE", "ACTIVE,LOCKED", "ACTIVE,SUSPENDED", "LOCKED,ACTIVE", "SUSPENDED,ACTIVE", "SUSPENDED,LOCKED"})
    void updateStatus_allowsValidTransitions(UserStatus from, UserStatus to) {
        User user = target(10, UserRole.STUDENT, from);
        stubStudent(10, true, ConsentScope.values());

        service.updateStatus(admin, 10, statusRequest(to));

        assertThat(user.getStatus()).isEqualTo(to);
        verify(refreshTokenService, to == UserStatus.ACTIVE ? never() : times(1)).revokeAll(10);
        verify(systemLogService).log(admin, AdminUserServiceImpl.ACTION_CHANGE_STATUS, "Users", 10, LogResult.SUCCESS,
                from + " -> " + to + ". Lý do: Vi phạm quy định");
    }

    private void stubStudent(int id, boolean emailVerified, ConsentScope... granted) {
        Student student = Student.builder().studentId(id).isEmailVerified(emailVerified).build();
        long t = 0;
        for (ConsentScope scope : granted) {
            student.getConsents().add(StudentConsent.builder().consentId((int) ++t).scopeType(scope)
                    .action(ConsentAction.GRANTED).consentedAt(LocalDateTime.of(2026, 12, 1, 8, 0).plusMinutes(t)).build());
        }
        when(studentRepository.findById(id)).thenReturn(Optional.of(student));
    }

    @Test
    void updateStatus_explainsWhyAPendingStudentCannotBeActivatedYet() {
        User user = target(10, UserRole.STUDENT, UserStatus.PENDING);
        stubStudent(10, false, ConsentScope.values());
        assertThatThrownBy(() -> service.updateStatus(admin, 10, statusRequest(UserStatus.ACTIVE)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("xác minh email");

        stubStudent(10, true, ConsentScope.values()[0]);
        assertThatThrownBy(() -> service.updateStatus(admin, 10, statusRequest(UserStatus.ACTIVE)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("còn thiếu " + (ConsentScope.values().length - 1));
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING);
    }

    @ParameterizedTest
    @CsvSource({"ACTIVE,PENDING", "ACTIVE,ACTIVE", "LOCKED,PENDING", "LOCKED,LOCKED"})
    void updateStatus_rejectsInvalidTransitions(UserStatus from, UserStatus to) {
        User user = target(10, UserRole.COUNSELOR, from);

        assertError(() -> service.updateStatus(admin, 10, statusRequest(to)), ErrorCode.INVALID_STATUS_TRANSITION);
        assertThat(user.getStatus()).isEqualTo(from);
    }

    @Test
    void updateStatus_rejectsSelfDeletedAndUnknownTargets() {
        when(userRepository.findById(1)).thenReturn(Optional.of(admin));
        assertError(() -> service.updateStatus(admin, 1, statusRequest(UserStatus.LOCKED)), ErrorCode.SELF_ACTION_FORBIDDEN);

        User deleted = target(11, UserRole.STUDENT, UserStatus.ACTIVE);
        deleted.setDeletedAt(java.time.LocalDateTime.now());
        assertError(() -> service.updateStatus(admin, 11, statusRequest(UserStatus.LOCKED)), ErrorCode.USER_NOT_EXISTED);

        when(userRepository.findById(99)).thenReturn(Optional.empty());
        assertError(() -> service.updateStatus(admin, 99, statusRequest(UserStatus.LOCKED)), ErrorCode.USER_NOT_EXISTED);
    }

    @Test
    void updateStatus_protectsLastActiveAdmin() {
        User otherAdmin = target(2, UserRole.ADMIN, UserStatus.ACTIVE);
        // Kịch bản tranh chấp: admin 1 đã bị khóa ở transaction khác, chỉ còn admin 2 đang hoạt động
        when(userRepository.lockByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE)).thenReturn(List.of(otherAdmin));

        assertError(() -> service.updateStatus(admin, 2, statusRequest(UserStatus.LOCKED)), ErrorCode.LAST_ACTIVE_ADMIN);
        assertThat(otherAdmin.getStatus()).isEqualTo(UserStatus.ACTIVE);

        when(userRepository.lockByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE)).thenReturn(List.of(admin, otherAdmin));
        service.updateStatus(admin, 2, statusRequest(UserStatus.LOCKED));
        assertThat(otherAdmin.getStatus()).isEqualTo(UserStatus.LOCKED);
    }

    // ------------------------------------------------------------------ Đặt lại mật khẩu / xóa

    @Test
    void resetPassword_setsNewHashAndRevokesSessions() {
        User user = target(10, UserRole.CONTACT, UserStatus.ACTIVE);

        TemporaryPasswordResponse response = service.resetPassword(admin, 10, reason);

        assertThat(passwordEncoder.matches(response.getTemporaryPassword(), user.getPasswordHash())).isTrue();
        verify(refreshTokenService).revokeAll(10);
        verify(systemLogService).log(admin, AdminUserServiceImpl.ACTION_RESET_PASSWORD, "Users", 10, LogResult.SUCCESS,
                "Lý do: Theo yêu cầu");
    }

    @Test
    void softDelete_marksUserAndStudentDeletedAndRemovesDevices() {
        User user = target(10, UserRole.STUDENT, UserStatus.ACTIVE);
        Student student = Student.builder().studentId(10).build();
        when(studentRepository.findById(10)).thenReturn(Optional.of(student));

        service.softDelete(admin, 10, reason);

        assertThat(user.isDeleted()).isTrue();
        assertThat(student.getDeletedAt()).isEqualTo(user.getDeletedAt());
        verify(refreshTokenService).revokeAll(10);
        verify(deviceTokenRepository).deleteAllByUserId(10);
    }

    @Test
    void softDelete_protectsLastActiveAdmin() {
        User otherAdmin = target(2, UserRole.ADMIN, UserStatus.ACTIVE);
        when(userRepository.lockByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE)).thenReturn(List.of(otherAdmin));

        assertError(() -> service.softDelete(admin, 2, reason), ErrorCode.LAST_ACTIVE_ADMIN);
        assertThat(otherAdmin.isDeleted()).isFalse();
    }

    // ------------------------------------------------------------------ Truy vấn

    @Test
    void search_rejectsUnknownSortField() {
        assertError(() -> service.search(new AdminUserService.UserFilter(null, null, null, false),
                PageRequest.of(0, 20, Sort.by("passwordHash"))), ErrorCode.INVALID_REQUEST);
        verify(userRepository, never()).findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Pageable.class));
    }

    @Test
    void getStats_fillsMissingCellsWithZeroAndComputesTotals() {
        when(userRepository.countGroupByRoleAndStatus()).thenReturn(List.of(
                cell(UserRole.STUDENT, UserStatus.ACTIVE, 7),
                cell(UserRole.STUDENT, UserStatus.PENDING, 3),
                cell(UserRole.COUNSELOR, UserStatus.LOCKED, 1)));

        UserStatsResponse stats = service.getStats();

        assertThat(stats.getTotal()).isEqualTo(11);
        assertThat(stats.getTotalByRole()).containsEntry(UserRole.STUDENT, 10L).containsEntry(UserRole.ADMIN, 0L);
        assertThat(stats.getTotalByStatus()).containsEntry(UserStatus.ACTIVE, 7L).containsEntry(UserStatus.SUSPENDED, 0L);
        assertThat(stats.getByRoleAndStatus().get(UserRole.CONTACT)).hasSize(4).containsValue(0L);
    }

    @Test
    void updateStatus_lockingCounselorAutoReleasesActiveSosToNeedRecontact() {
        User counselorUser = target(15, UserRole.COUNSELOR, UserStatus.ACTIVE);
        Counselor lockedCounselor = Counselor.builder().counselorId(15).user(counselorUser).fullName("CV Bi Khoa").build();
        User otherCounselor = User.builder().userId(16).username("cv16").role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        Student stu = Student.builder().studentId(30).studentCode("24520030").fullName("SV 30").build();
        SupportRequest activeSos = SupportRequest.builder()
                .requestId(90)
                .requestCode("SOS-LOCK-90")
                .student(stu)
                .assignedTo(lockedCounselor)
                .acknowledgedAt(java.time.LocalDateTime.now())
                .status(RequestStatus.ACKNOWLEDGED)
                .build();

        SupportRequestRepository reqRepo = mock(SupportRequestRepository.class);
        DutyShiftRepository shiftRepo = mock(DutyShiftRepository.class);
        RequestActionRepository actionRepo = mock(RequestActionRepository.class);
        NotificationRepository notiRepo = mock(NotificationRepository.class);
        StaffPushService pushService = mock(StaffPushService.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        AdminUserServiceImpl wired = new AdminUserServiceImpl(
                userRepository, counselorRepository, studentRepository,
                mock(EmergencyContactRepository.class), deviceTokenRepository, refreshTokenService,
                systemLogService, passwordEncoder, shiftRepo, reqRepo, actionRepo, notiRepo, pushService, publisher, null);

        when(reqRepo.findActiveAssignedForUpdate(eq(15), any(), any())).thenReturn(List.of(activeSos));
        when(userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE))
                .thenReturn(List.of(otherCounselor));
        when(shiftRepo.countUpcomingByCounselor(eq(15), any())).thenReturn(2L);

        wired.updateStatus(admin, 15, statusRequest(UserStatus.LOCKED));

        assertThat(activeSos.getAssignedTo()).isNull();
        assertThat(activeSos.getAcknowledgedAt()).isNull();
        assertThat(activeSos.getStatus()).isEqualTo(RequestStatus.NEED_RECONTACT);
        verify(reqRepo).save(activeSos);
        verify(actionRepo).save(argThat((RequestAction a) ->
                "AUTO_RELEASED".equals(a.getActionType()) && lockedCounselor.equals(a.getPerformedBy())));
        verify(notiRepo).saveAll(anyList());
        verify(pushService).pushSosEscalation(List.of(16), StaffPushService.Kind.SOS_BACKUP_ESCALATION, 90);
        verify(publisher).publishEvent(argThat((SosStatusUpdatedEvent e) ->
                e.getRequestId().equals(90) && "REOPENED_FOR_HANDOVER".equals(e.getUpdateKind())));
        verify(systemLogService).log(eq(admin), eq(AdminUserServiceImpl.ACTION_CHANGE_STATUS), eq("Users"), eq(15),
                eq(LogResult.SUCCESS), argThat(msg -> msg.contains("trả 1 sự kiện SOS") && msg.contains("2 ca trực")));
    }

    private static UserRepository.RoleStatusCount cell(UserRole role, UserStatus status, long total) {
        return new UserRepository.RoleStatusCount() {
            public UserRole getRole() { return role; }
            public UserStatus getStatus() { return status; }
            public long getTotal() { return total; }
        };
    }
}
