package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.dto.admin.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.RequestAction;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.StudentConsent;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentScope;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.event.SosStatusUpdatedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.repository.specification.UserSpecifications;
import com.se100.se100backend.service.AdminUserService;
import com.se100.se100backend.service.RefreshTokenService;
import com.se100.se100backend.service.StaffPushService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import com.se100.se100backend.util.TemporaryPasswordGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdminUserServiceImpl implements AdminUserService {

    static final String ACTION_VIEW_USER = "ADMIN_VIEW_USER";
    static final String ACTION_CREATE_STAFF = "ADMIN_CREATE_STAFF";
    static final String ACTION_CHANGE_STATUS = "ADMIN_CHANGE_STATUS";
    static final String ACTION_RESET_PASSWORD = "ADMIN_RESET_PASSWORD";
    static final String ACTION_DELETE_USER = "ADMIN_DELETE_USER";

    private static final String TARGET_USERS = "Users";
    private static final Set<String> SORTABLE_FIELDS = Set.of("userId", "username", "role", "status", "createdAt", "updatedAt");
    private static final Set<UserRole> STAFF_ROLES = EnumSet.of(UserRole.COUNSELOR, UserRole.ADMIN);

    /** Bước chuyển trạng thái hợp lệ. Không cho quay về PENDING */
    private static final Map<UserStatus, Set<UserStatus>> ALLOWED_TRANSITIONS = Map.of(
            UserStatus.PENDING, EnumSet.of(UserStatus.ACTIVE, UserStatus.LOCKED),
            UserStatus.ACTIVE, EnumSet.of(UserStatus.LOCKED, UserStatus.SUSPENDED),
            UserStatus.LOCKED, EnumSet.of(UserStatus.ACTIVE, UserStatus.SUSPENDED),
            UserStatus.SUSPENDED, EnumSet.of(UserStatus.ACTIVE, UserStatus.LOCKED));

    private static final List<RequestStatus> ACTIVE_SOS_STATUSES = List.of(
            RequestStatus.PENDING, RequestStatus.ACKNOWLEDGED, RequestStatus.IN_PROGRESS, RequestStatus.NEED_RECONTACT, RequestStatus.OVERDUE);

    private final UserRepository userRepository;
    private final CounselorRepository counselorRepository;
    private final StudentRepository studentRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final RefreshTokenService refreshTokenService;
    private final SystemLogService systemLogService;
    private final PasswordEncoder passwordEncoder;
    private final DutyShiftRepository dutyShiftRepository;
    private final SupportRequestRepository supportRequestRepository;
    private final RequestActionRepository requestActionRepository;
    private final NotificationRepository notificationRepository;
    private final StaffPushService staffPushService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AdminUserServiceImpl(
            UserRepository userRepository,
            CounselorRepository counselorRepository,
            StudentRepository studentRepository,
            EmergencyContactRepository emergencyContactRepository,
            DeviceTokenRepository deviceTokenRepository,
            RefreshTokenService refreshTokenService,
            SystemLogService systemLogService,
            PasswordEncoder passwordEncoder
    ) {
        this(userRepository, counselorRepository, studentRepository, emergencyContactRepository,
                deviceTokenRepository, refreshTokenService, systemLogService, passwordEncoder,
                null, null, null, null, null, null, Clock.system(TimeConfig.DEFAULT_ZONE));
    }

    public AdminUserServiceImpl(
            UserRepository userRepository,
            CounselorRepository counselorRepository,
            StudentRepository studentRepository,
            EmergencyContactRepository emergencyContactRepository,
            DeviceTokenRepository deviceTokenRepository,
            RefreshTokenService refreshTokenService,
            SystemLogService systemLogService,
            PasswordEncoder passwordEncoder,
            DutyShiftRepository dutyShiftRepository,
            SupportRequestRepository supportRequestRepository,
            Clock clock
    ) {
        this(userRepository, counselorRepository, studentRepository, emergencyContactRepository,
                deviceTokenRepository, refreshTokenService, systemLogService, passwordEncoder,
                dutyShiftRepository, supportRequestRepository, null, null, null, null, clock);
    }

    @Autowired
    public AdminUserServiceImpl(
            UserRepository userRepository,
            CounselorRepository counselorRepository,
            StudentRepository studentRepository,
            EmergencyContactRepository emergencyContactRepository,
            DeviceTokenRepository deviceTokenRepository,
            RefreshTokenService refreshTokenService,
            SystemLogService systemLogService,
            PasswordEncoder passwordEncoder,
            DutyShiftRepository dutyShiftRepository,
            SupportRequestRepository supportRequestRepository,
            RequestActionRepository requestActionRepository,
            NotificationRepository notificationRepository,
            StaffPushService staffPushService,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.counselorRepository = counselorRepository;
        this.studentRepository = studentRepository;
        this.emergencyContactRepository = emergencyContactRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.refreshTokenService = refreshTokenService;
        this.systemLogService = systemLogService;
        this.passwordEncoder = passwordEncoder;
        this.dutyShiftRepository = dutyShiftRepository;
        this.supportRequestRepository = supportRequestRepository;
        this.requestActionRepository = requestActionRepository;
        this.notificationRepository = notificationRepository;
        this.staffPushService = staffPushService;
        this.eventPublisher = eventPublisher;
        this.clock = clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    // ------------------------------------------------------------------ Truy vấn

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserSummaryResponse> search(UserFilter filter, Pageable pageable) {
        validateSort(pageable.getSort());

        Specification<User> spec = Specification.unrestricted();
        if (filter.role() != null) {
            spec = spec.and(UserSpecifications.hasRole(filter.role()));
        }
        if (filter.status() != null) {
            spec = spec.and(UserSpecifications.hasStatus(filter.status()));
        }
        if (StringUtils.hasText(filter.keyword())) {
            spec = spec.and(UserSpecifications.matchesKeyword(filter.keyword()));
        }
        if (!filter.includeDeleted()) {
            spec = spec.and(UserSpecifications.notDeleted());
        }

        Page<User> page = userRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toSummaries);
    }

    @Override
    @Transactional(readOnly = true)
    public UserStatsResponse getStats() {
        Map<UserRole, Map<UserStatus, Long>> matrix = new EnumMap<>(UserRole.class);
        for (UserRole role : UserRole.values()) {
            Map<UserStatus, Long> row = new EnumMap<>(UserStatus.class);
            for (UserStatus status : UserStatus.values()) {
                row.put(status, 0L);
            }
            matrix.put(role, row);
        }
        userRepository.countGroupByRoleAndStatus()
                .forEach(cell -> matrix.get(cell.getRole()).put(cell.getStatus(), cell.getTotal()));

        Map<UserRole, Long> byRole = new EnumMap<>(UserRole.class);
        Map<UserStatus, Long> byStatus = new EnumMap<>(UserStatus.class);
        matrix.forEach((role, row) -> row.forEach((status, count) -> {
            byRole.merge(role, count, Long::sum);
            byStatus.merge(status, count, Long::sum);
        }));

        return UserStatsResponse.builder()
                .total(byRole.values().stream().mapToLong(Long::longValue).sum())
                .totalByRole(byRole)
                .totalByStatus(byStatus)
                .byRoleAndStatus(matrix)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetailResponse getDetail(User admin, Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        // Xem hồ sơ cá nhân cũng được ghi lại để truy vết ai đã xem dữ liệu sinh viên
        systemLogService.log(admin, ACTION_VIEW_USER, TARGET_USERS, userId, LogResult.SUCCESS, null);
        return toDetail(user);
    }

    // ------------------------------------------------------------------ Thay đổi

    @Override
    @Transactional
    public TemporaryPasswordResponse createStaffAccount(User admin, CreateStaffAccountRequest request) {
        if (!STAFF_ROLES.contains(request.getRole())) {
            throw new AppException(ErrorCode.INVALID_STAFF_ROLE);
        }
        if (request.getRole() == UserRole.COUNSELOR && !StringUtils.hasText(request.getFullName())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Họ tên là bắt buộc khi tạo tài khoản chuyên viên");
        }
        String username = request.getUsername().trim();
        if (userRepository.existsByUsername(username)) {
            throw new AppException(ErrorCode.USER_EXISTED);
        }

        String temporaryPassword = TemporaryPasswordGenerator.generate();
        User user;
        try {
            user = userRepository.saveAndFlush(User.builder()
                    .username(username)
                    .passwordHash(passwordEncoder.encode(temporaryPassword))
                    .role(request.getRole())
                    .status(UserStatus.ACTIVE)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(ErrorCode.USER_EXISTED);
        }

        if (request.getRole() == UserRole.COUNSELOR) {
            counselorRepository.save(Counselor.builder()
                    .user(user)
                    .fullName(request.getFullName().trim())
                    .specialization(request.getSpecialization())
                    .internalPhone(StringUtils.hasText(request.getInternalPhone()) ? request.getInternalPhone().trim() : null)
                    .build());
        }

        systemLogService.log(admin, ACTION_CREATE_STAFF, TARGET_USERS, user.getUserId(), LogResult.SUCCESS,
                "Tạo tài khoản " + request.getRole() + " '" + username + "'");
        return TemporaryPasswordResponse.builder()
                .account(toDetail(user))
                .temporaryPassword(temporaryPassword)
                .build();
    }

    @Override
    @Transactional
    public UserDetailResponse updateStatus(User admin, Integer userId, UpdateAccountStatusRequest request) {
        User user = findModifiableTarget(admin, userId, ACTION_CHANGE_STATUS);
        UserStatus from = user.getStatus();
        UserStatus to = request.getStatus();

        if (!ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            systemLogService.log(admin, ACTION_CHANGE_STATUS, TARGET_USERS, userId, LogResult.DENIED, from + " -> " + to);
            throw new AppException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Không thể chuyển tài khoản từ " + from + " sang " + to);
        }
        if (user.getRole() == UserRole.STUDENT && from == UserStatus.PENDING && to == UserStatus.ACTIVE) {
            ensureStudentReadyForActivation(admin, user);
        }
        if (to != UserStatus.ACTIVE) {
            ensureNotLastActiveAdmin(admin, user, ACTION_CHANGE_STATUS);
            // Access token bị chặn ngay ở JwtAuthenticationFilter; thu hồi refresh token để không làm mới được
            refreshTokenService.revokeAll(userId);
        }

        user.setStatus(to);
        int releasedSos = to != UserStatus.ACTIVE
                ? releaseOrphanedActiveSos(admin, user, "khóa tài khoản (" + from + " -> " + to + ")")
                : 0;
        String warning = to != UserStatus.ACTIVE ? counselorCommitmentWarning(user, releasedSos) : "";
        systemLogService.log(admin, ACTION_CHANGE_STATUS, TARGET_USERS, userId, LogResult.SUCCESS,
                from + " -> " + to + ". Lý do: " + request.getReason().trim() + warning);
        return toDetail(user);
    }

    /** Kiểm tra trước điều kiện của trigger fn_student_activation để báo đúng lý do thay vì lỗi 409 chung. */
    private void ensureStudentReadyForActivation(User admin, User user) {
        Student student = studentRepository.findById(user.getUserId()).orElse(null);
        String reason = null;
        if (student == null || !Boolean.TRUE.equals(student.getIsEmailVerified())) {
            reason = "Sinh viên chưa xác minh email trường nên chưa thể kích hoạt. Sinh viên cần nhập mã OTP gửi tới email.";
        } else {
            List<StudentConsent> newestFirst = student.getConsents().stream()
                    .sorted(Comparator.comparing(StudentConsent::getConsentedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparing(StudentConsent::getConsentId, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .reversed())
                    .toList();
            int missing = ConsentScope.values().length - StudentConsentServiceImpl.grantedScopes(newestFirst).size();
            if (missing > 0) {
                reason = "Sinh viên chưa đồng ý đủ " + ConsentScope.values().length
                        + " phạm vi thu thập dữ liệu (còn thiếu " + missing + ") nên chưa thể kích hoạt.";
            }
        }
        if (reason != null) {
            systemLogService.log(admin, ACTION_CHANGE_STATUS, TARGET_USERS, user.getUserId(), LogResult.DENIED, reason);
            throw new AppException(ErrorCode.STUDENT_NOT_VERIFIED, reason);
        }
    }

    @Override
    @Transactional
    public TemporaryPasswordResponse resetPassword(User admin, Integer userId, AccountActionRequest request) {
        User user = findModifiableTarget(admin, userId, ACTION_RESET_PASSWORD);

        String temporaryPassword = TemporaryPasswordGenerator.generate();
        user.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        refreshTokenService.revokeAll(userId);

        systemLogService.log(admin, ACTION_RESET_PASSWORD, TARGET_USERS, userId, LogResult.SUCCESS,
                "Lý do: " + request.getReason().trim());
        return TemporaryPasswordResponse.builder()
                .account(toDetail(user))
                .temporaryPassword(temporaryPassword)
                .build();
    }

    @Override
    @Transactional
    public void softDelete(User admin, Integer userId, AccountActionRequest request) {
        User user = findModifiableTarget(admin, userId, ACTION_DELETE_USER);
        ensureNotLastActiveAdmin(admin, user, ACTION_DELETE_USER);

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        user.setDeletedAt(now);
        if (user.getRole() == UserRole.STUDENT) {
            studentRepository.findById(userId).ifPresent(student -> student.setDeletedAt(now));
        }
        refreshTokenService.revokeAll(userId);
        // Tài khoản đã xóa không được nhận thông báo SOS / cảnh báo nữa
        deviceTokenRepository.deleteAllByUserId(userId);

        int releasedSos = releaseOrphanedActiveSos(admin, user, "xóa tài khoản");
        String warning = counselorCommitmentWarning(user, releasedSos);
        systemLogService.log(admin, ACTION_DELETE_USER, TARGET_USERS, userId, LogResult.SUCCESS,
                "Lý do: " + request.getReason().trim() + warning);
    }

    private int releaseOrphanedActiveSos(User admin, User targetUser, String actionReason) {
        if (targetUser.getRole() != UserRole.COUNSELOR || supportRequestRepository == null) {
            return 0;
        }
        List<SupportRequest> activeRequests = supportRequestRepository.findActiveAssignedForUpdate(
                targetUser.getUserId(),
                List.of(RequestSource.STUDENT_SOS, RequestSource.COUNSELOR_INITIATED),
                ACTIVE_SOS_STATUSES);
        if (activeRequests == null || activeRequests.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE));
        List<User> otherActiveCounselors = userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE)
                .stream()
                .filter(u -> !Objects.equals(u.getUserId(), targetUser.getUserId()))
                .toList();
        List<Integer> recipientIds = otherActiveCounselors.stream().map(User::getUserId).toList();

        for (SupportRequest req : activeRequests) {
            Counselor previousCounselor = req.getAssignedTo();
            req.setAssignedTo(null);
            req.setAcknowledgedAt(null);
            req.setStatus(RequestStatus.NEED_RECONTACT);
            supportRequestRepository.save(req);

            if (requestActionRepository != null && previousCounselor != null) {
                requestActionRepository.save(RequestAction.builder()
                        .request(req)
                        .actionType("AUTO_RELEASED")
                        .note("Tự động trả về hàng đợi do " + actionReason)
                        .performedBy(previousCounselor)
                        .build());
            }

            if (notificationRepository != null && !otherActiveCounselors.isEmpty()) {
                notificationRepository.saveAll(otherActiveCounselors.stream().map(recipient -> Notification.builder()
                        .recipientUser(recipient)
                        .request(req)
                        .type(NotificationType.BACKUP_ESCALATION)
                        .title("SOS cần tiếp nhận lại")
                        .body("Sự kiện SOS " + req.getRequestCode() + " vừa được trả về hàng đợi do chuyên viên ngừng hoạt động.")
                        .status(NotificationStatus.SENT)
                        .sentAt(now)
                        .build()).toList());
            }

            if (staffPushService != null && !recipientIds.isEmpty()) {
                staffPushService.pushSosEscalation(recipientIds, StaffPushService.Kind.SOS_BACKUP_ESCALATION, req.getRequestId());
            }

            if (eventPublisher != null) {
                eventPublisher.publishEvent(new SosStatusUpdatedEvent(
                        req.getRequestId(),
                        "REOPENED_FOR_HANDOVER",
                        "Chuyên viên phụ trách đang được điều phối lại",
                        "Sự kiện SOS của sinh viên đang được chuyển sang chuyên viên trực khác tiếp nhận."));
            }

            systemLogService.log(admin, "ADMIN_AUTO_RELEASE_SOS", "SupportRequest", req.getRequestId(),
                    LogResult.SUCCESS, "Tự động trả SOS " + req.getRequestCode() + " về hàng đợi (" + actionReason + ")");
        }
        return activeRequests.size();
    }

    private String counselorCommitmentWarning(User user, int releasedSosCount) {
        if (user.getRole() != UserRole.COUNSELOR) {
            return "";
        }
        LocalDateTime now = LocalDateTime.now(clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE));
        long shifts = dutyShiftRepository != null ? dutyShiftRepository.countUpcomingByCounselor(user.getUserId(), now) : 0;
        if (shifts == 0 && releasedSosCount == 0) {
            return "";
        }
        return " [Đã tự động trả " + releasedSosCount + " sự kiện SOS về hàng đợi; còn " + shifts + " ca trực sắp tới cần đổi người]";
    }

    // ------------------------------------------------------------------ Hỗ trợ

    /** Tài khoản đích phải tồn tại, chưa xóa mềm và không phải chính admin đang thao tác */
    private User findModifiableTarget(User admin, Integer userId, String action) {
        User user = userRepository.findById(userId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (user.getUserId().equals(admin.getUserId())) {
            systemLogService.log(admin, action, TARGET_USERS, userId, LogResult.DENIED, "Thao tác trên chính mình");
            throw new AppException(ErrorCode.SELF_ACTION_FORBIDDEN);
        }
        return user;
    }

    private void ensureNotLastActiveAdmin(User admin, User target, String action) {
        if (target.getRole() != UserRole.ADMIN || target.getStatus() != UserStatus.ACTIVE) {
            return;
        }
        if (userRepository.lockByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE).size() <= 1) {
            systemLogService.log(admin, action, TARGET_USERS, target.getUserId(), LogResult.DENIED, "Quản trị viên cuối cùng");
            throw new AppException(ErrorCode.LAST_ACTIVE_ADMIN);
        }
    }

    private static void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new AppException(ErrorCode.INVALID_REQUEST,
                        "Không hỗ trợ sắp xếp theo '" + order.getProperty() + "'. Cho phép: " + SORTABLE_FIELDS);
            }
        }
    }

    /** Lấy họ tên theo lô để tránh N+1 truy vấn trên mỗi trang */
    private UserAvatarService userAvatarService;
    private CounselorRatingRepository counselorRatingRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setUserAvatarService(UserAvatarService userAvatarService) {
        this.userAvatarService = userAvatarService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCounselorRatingRepository(CounselorRatingRepository counselorRatingRepository) {
        this.counselorRatingRepository = counselorRatingRepository;
    }

    private List<UserSummaryResponse> toSummaries(List<User> users) {
        Map<Integer, String> names = resolveFullNames(users);
        Map<Integer, String> avatars = userAvatarService != null
                ? userAvatarService.resolveAvatarUrls(users.stream().map(User::getUserId).toList())
                : Map.of();
        return users.stream().map(user -> UserSummaryResponse.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .fullName(names.get(user.getUserId()))
                .avatarUrl(avatars.get(user.getUserId()))
                .role(user.getRole())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .deletedAt(user.getDeletedAt())
                .build()).toList();
    }

    private Map<Integer, String> resolveFullNames(List<User> users) {
        Map<UserRole, List<Integer>> idsByRole = users.stream()
                .collect(Collectors.groupingBy(User::getRole, () -> new EnumMap<>(UserRole.class),
                        Collectors.mapping(User::getUserId, Collectors.toList())));
        Map<Integer, String> names = new HashMap<>();

        List<Integer> counselorIds = idsByRole.getOrDefault(UserRole.COUNSELOR, List.of());
        if (!counselorIds.isEmpty()) {
            counselorRepository.findAllById(counselorIds)
                    .forEach(counselor -> names.put(counselor.getCounselorId(), counselor.getFullName()));
        }
        List<Integer> studentIds = idsByRole.getOrDefault(UserRole.STUDENT, List.of());
        if (!studentIds.isEmpty()) {
            studentRepository.findAllById(studentIds)
                    .forEach(student -> names.put(student.getStudentId(), student.getFullName()));
        }
        List<Integer> contactIds = idsByRole.getOrDefault(UserRole.CONTACT, List.of());
        if (!contactIds.isEmpty()) {
            // Users không có họ tên: lấy tên đã khai ở liên kết ưu tiên cao nhất (query đã sắp theo Priority)
            emergencyContactRepository.findActiveByUserIdIn(contactIds)
                    .forEach(contact -> names.putIfAbsent(contact.getUser().getUserId(), contact.getFullName()));
        }
        return names;
    }

    private UserDetailResponse toDetail(User user) {
        UserDetailResponse.UserDetailResponseBuilder builder = UserDetailResponse.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .avatarUrl(userAvatarService != null ? userAvatarService.resolveAvatarUrl(user.getUserId()) : null)
                .role(user.getRole())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .deletedAt(user.getDeletedAt());

        switch (user.getRole()) {
            case COUNSELOR -> {
                counselorRepository.findById(user.getUserId()).ifPresent(counselor -> builder
                        .fullName(counselor.getFullName())
                        .specialization(counselor.getSpecialization())
                        .internalPhone(counselor.getInternalPhone()));
                if (counselorRatingRepository != null) {
                    counselorRatingRepository.findAggregatesByCounselorIds(List.of(user.getUserId()))
                            .stream().findFirst().ifPresent(agg -> {
                                long cnt = agg.getRatingCount() != null ? agg.getRatingCount() : 0L;
                                Double avg = (cnt > 0 && agg.getAverageRating() != null)
                                        ? Math.round(agg.getAverageRating() * 10.0) / 10.0
                                        : null;
                                builder.averageRating(avg).ratingCount(cnt);
                            });
                }
            }
            case STUDENT -> studentRepository.findById(user.getUserId()).ifPresent(student -> builder
                    .fullName(student.getFullName())
                    .studentCode(student.getStudentCode())
                    .email(student.getEmail())
                    .personalEmail(student.getPersonalEmail())
                    .isEmailVerified(student.getIsEmailVerified())
                    .phoneNumber(student.getPhoneNumber())
                    .isPhoneVerified(student.getIsPhoneVerified())
                    .dateOfBirth(student.getDateOfBirth())
                    .gender(student.getGender())
                    .university(student.getUniversity())
                    .faculty(student.getFaculty())
                    .major(student.getMajor())
                    .admissionYear(student.getAdmissionYear())
                    .currentAddress(student.getCurrentAddress()));
            case CONTACT -> {
                List<EmergencyContact> links = emergencyContactRepository.findActiveByUserId(user.getUserId());
                links.stream().findFirst().map(EmergencyContact::getFullName).ifPresent(builder::fullName);
                builder.linkedStudents(links.stream().map(LinkedStudentResponse::from).toList());
            }
            default -> {
            }
        }
        return builder.build();
    }
}
