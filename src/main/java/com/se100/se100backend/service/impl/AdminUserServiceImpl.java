package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.dto.admin.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.repository.specification.UserSpecifications;
import com.se100.se100backend.service.AdminUserService;
import com.se100.se100backend.service.RefreshTokenService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.util.TemporaryPasswordGenerator;
import org.springframework.beans.factory.annotation.Autowired;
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
                null, null, Clock.system(TimeConfig.DEFAULT_ZONE));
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
        if (to != UserStatus.ACTIVE) {
            ensureNotLastActiveAdmin(admin, user, ACTION_CHANGE_STATUS);
            // Access token bị chặn ngay ở JwtAuthenticationFilter; thu hồi refresh token để không làm mới được
            refreshTokenService.revokeAll(userId);
        }

        user.setStatus(to);
        String warning = to != UserStatus.ACTIVE ? counselorCommitmentWarning(user) : "";
        systemLogService.log(admin, ACTION_CHANGE_STATUS, TARGET_USERS, userId, LogResult.SUCCESS,
                from + " -> " + to + ". Lý do: " + request.getReason().trim() + warning);
        return toDetail(user);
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

        LocalDateTime now = LocalDateTime.now();
        user.setDeletedAt(now);
        if (user.getRole() == UserRole.STUDENT) {
            studentRepository.findById(userId).ifPresent(student -> student.setDeletedAt(now));
        }
        refreshTokenService.revokeAll(userId);
        // Tài khoản đã xóa không được nhận thông báo SOS / cảnh báo nữa
        deviceTokenRepository.deleteAllByUserId(userId);

        String warning = counselorCommitmentWarning(user);
        systemLogService.log(admin, ACTION_DELETE_USER, TARGET_USERS, userId, LogResult.SUCCESS,
                "Lý do: " + request.getReason().trim() + warning);
    }

    private String counselorCommitmentWarning(User user) {
        if (user.getRole() != UserRole.COUNSELOR) {
            return "";
        }
        LocalDateTime now = LocalDateTime.now(clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE));
        long shifts = dutyShiftRepository != null ? dutyShiftRepository.countUpcomingByCounselor(user.getUserId(), now) : 0;
        long activeSos = supportRequestRepository != null
                ? supportRequestRepository.countActiveAssignedBySourcesAndStatuses(
                        user.getUserId(), List.of(RequestSource.STUDENT_SOS, RequestSource.COUNSELOR_INITIATED), ACTIVE_SOS_STATUSES)
                : 0;
        if (shifts == 0 && activeSos == 0) {
            return "";
        }
        return " [Cảnh báo: còn " + shifts + " ca trực sắp tới, " + activeSos + " sự kiện SOS đang phụ trách]";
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
    private List<UserSummaryResponse> toSummaries(List<User> users) {
        Map<Integer, String> names = resolveFullNames(users);
        return users.stream().map(user -> UserSummaryResponse.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .fullName(names.get(user.getUserId()))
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
                .role(user.getRole())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .deletedAt(user.getDeletedAt());

        switch (user.getRole()) {
            case COUNSELOR -> counselorRepository.findById(user.getUserId()).ifPresent(counselor -> builder
                    .fullName(counselor.getFullName())
                    .specialization(counselor.getSpecialization())
                    .internalPhone(counselor.getInternalPhone()));
            case STUDENT -> studentRepository.findById(user.getUserId()).ifPresent(student -> builder
                    .fullName(student.getFullName())
                    .studentCode(student.getStudentCode())
                    .email(student.getEmail())
                    .isEmailVerified(student.getIsEmailVerified())
                    .phoneNumber(student.getPhoneNumber())
                    .isPhoneVerified(student.getIsPhoneVerified())
                    .faculty(student.getFaculty())
                    .major(student.getMajor()));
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
