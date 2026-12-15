package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.sos.AddSosNoteRequest;
import com.se100.se100backend.dto.sos.SosResponse;
import com.se100.se100backend.dto.sos.TriggerSosRequest;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.DutyShift;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.RequestUpdate;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.event.SosAlertTriggeredEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.DutyShiftRepository;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.RequestUpdateRepository;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.service.SosService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.util.ServiceHoursFormatter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SosServiceImpl implements SosService {

    private final SupportRequestRepository supportRequestRepository;
    private final StudentRepository studentRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final EmergencyAlertRepository emergencyAlertRepository;
    private final RequestUpdateRepository requestUpdateRepository;
    private final ServiceHourRepository serviceHourRepository;
    private final DutyShiftRepository dutyShiftRepository;
    private final SystemLogService systemLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_RANDOM_LENGTH = 6;
    private static final int MAX_CODE_GENERATION_RETRIES = 5;
    private static final String MISCLICK_PREFIX = "[BÁO BẤM NHẦM / ĐÃ AN TOÀN]";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");
    private final SecureRandom secureRandom = new SecureRandom();

    private static final List<RequestStatus> ACTIVE_STATUSES = List.of(
            RequestStatus.PENDING,
            RequestStatus.ACKNOWLEDGED,
            RequestStatus.IN_PROGRESS,
            RequestStatus.NEED_RECONTACT,
            RequestStatus.OVERDUE
    );

    @Override
    @Transactional
    public SosResponse triggerSos(User studentUser, TriggerSosRequest request) {
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> {
                    systemLogService.log(studentUser, "TRIGGER_SOS", "SupportRequest", null,
                            LogResult.DENIED, "Tài khoản sinh viên không tồn tại");
                    return new AppException(ErrorCode.USER_NOT_EXISTED);
                });

        // 1. Kiểm tra IdempotencyKey (FR-30, NFR-07): đã từng gửi với key này thì trả lại bản ghi cũ
        Optional<SupportRequest> existingByKey = supportRequestRepository.findByStudentAndIdempotencyKey(
                student, request.getIdempotencyKey());
        if (existingByKey.isPresent()) {
            log.info("Phát hiện SOS trùng idempotencyKey={} của studentId={}. Trả lại sự kiện đã tạo.",
                    request.getIdempotencyKey(), student.getStudentId());
            return buildSosResponse(existingByKey.get(), student);
        }

        // 2. Chống tạo nhiều sự kiện SOS khi sinh viên đang có SOS chưa đóng (Acceptance Criteria SE1-39):
        // Nếu sinh viên đang có 1 sự kiện SOS ở trạng thái ACTIVE (chưa đóng bởi chuyên viên),
        // mọi lần bấm tiếp theo chỉ cập nhật tọa độ GPS mới nhất và trả về sự kiện hiện tại, KHÔNG tạo bản ghi mới.
        Optional<SupportRequest> activeSos = supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                student, RequestSource.STUDENT_SOS, ACTIVE_STATUSES);
        if (activeSos.isPresent()) {
            SupportRequest existing = activeSos.get();
            log.info("Sinh viên studentId={} đang có sự kiện SOS chưa đóng (requestId={}, code={}). Trả lại sự kiện hiện tại.",
                    student.getStudentId(), existing.getRequestId(), existing.getRequestCode());
            if (request.getLatitude() != null && request.getLongitude() != null) {
                existing.setLatitude(request.getLatitude());
                existing.setLongitude(request.getLongitude());
                supportRequestRepository.save(existing);
            }
            return buildSosResponse(existing, student);
        }

        // 3. Chuẩn bị thông tin tạo mới sự kiện SOS (giờ phục vụ & ca trực luôn dùng giờ chuẩn Việt Nam trên server)
        for (int attempt = 1; attempt <= MAX_CODE_GENERATION_RETRIES; attempt++) {
            String requestCode = generateSosRequestCode();
            if (supportRequestRepository.existsByRequestCode(requestCode)) {
                continue;
            }

            LocalDateTime serverNow = LocalDateTime.now(effectiveClock());
            LocalDateTime clientTriggerTime = request.getTriggeredAt() != null
                    ? request.getTriggeredAt()
                    : serverNow;
            DutyShift coveringShift = resolveCoveringShift(serverNow);

            SupportRequest entity = SupportRequest.builder()
                    .requestCode(requestCode)
                    .idempotencyKey(request.getIdempotencyKey())
                    .student(student)
                    .createdBy(studentUser)
                    .shift(coveringShift)
                    .source(RequestSource.STUDENT_SOS)
                    .status(RequestStatus.PENDING)
                    .latitude(request.getLatitude())
                    .longitude(request.getLongitude())
                    .triggeredAt(clientTriggerTime)
                    .isOutOfHours(isOutsideServiceHours(serverNow))
                    .contactPhone(student.getPhoneNumber())
                    .description("Tín hiệu khẩn cấp SOS từ ứng dụng sinh viên")
                    .build();

            try {
                SupportRequest saved = supportRequestRepository.saveAndFlush(entity);
                log.info("Sinh viên studentId={} đã kích hoạt SOS mã requestCode={}, id={}",
                    student.getStudentId(), saved.getRequestCode(), saved.getRequestId());

                // Phát sự kiện để module cảnh báo xử lý sau khi transaction commit (AFTER_COMMIT)
                eventPublisher.publishEvent(new SosAlertTriggeredEvent(saved, student));

                // Ghi audit log
                systemLogService.log(studentUser, "TRIGGER_SOS", "SupportRequest",
                        saved.getRequestId(), LogResult.SUCCESS, "Kích hoạt tín hiệu SOS khẩn cấp");

                return buildSosResponse(saved, student);
            } catch (DataIntegrityViolationException ex) {
                // Bắt xung đột idempotencyKey hoặc uq_req_student_active_sos khi 2 luồng chạy đồng thời
                log.warn("Xung đột khóa đồng thời khi lưu SOS cho studentId={}, thử tìm lại bản ghi hiện hành",
                        student.getStudentId());
                Optional<SupportRequest> concurrentSaved = supportRequestRepository.findByStudentAndIdempotencyKey(
                        student, request.getIdempotencyKey());
                if (concurrentSaved.isPresent()) {
                    return buildSosResponse(concurrentSaved.get(), student);
                }
                Optional<SupportRequest> concurrentActive = supportRequestRepository
                        .findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                student, RequestSource.STUDENT_SOS, ACTIVE_STATUSES);
                if (concurrentActive.isPresent()) {
                    SupportRequest active = concurrentActive.get();
                    if (request.getLatitude() != null && request.getLongitude() != null) {
                        active.setLatitude(request.getLatitude());
                        active.setLongitude(request.getLongitude());
                        supportRequestRepository.save(active);
                    }
                    return buildSosResponse(active, student);
                }
                if (attempt == MAX_CODE_GENERATION_RETRIES) {
                    throw new AppException(ErrorCode.DATA_CONFLICT,
                            "Không thể hoàn tất gửi SOS do xung đột dữ liệu. Vui lòng thử lại.");
                }
            }
        }

        throw new AppException(ErrorCode.DATA_CONFLICT, "Không thể tạo sự kiện SOS vào lúc này. Vui lòng thử lại.");
    }

    private java.time.Clock effectiveClock() {
        return clock != null ? clock : java.time.Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    private DutyShift resolveCoveringShift(LocalDateTime serverNow) {
        if (dutyShiftRepository == null || serverNow == null) {
            return null;
        }
        List<DutyShift> shifts = dutyShiftRepository.findCovering(serverNow);
        if (shifts == null || shifts.isEmpty()) {
            return null;
        }
        return shifts.stream()
                .filter(shift -> isCounselorActive(shift.getPrimaryCounselor()) || isCounselorActive(shift.getBackupCounselor()))
                .findFirst()
                .orElse(shifts.getFirst());
    }

    private static boolean isCounselorActive(Counselor counselor) {
        return counselor != null && counselor.getUser() != null && counselor.getUser().isActive();
    }

    private boolean isOutsideServiceHours(LocalDateTime moment) {
        if (serviceHourRepository == null || moment == null) {
            return false;
        }
        List<com.se100.se100backend.entity.ServiceHour> hours = serviceHourRepository.findAllByOrderByDayOfWeekAsc();
        if (hours == null || hours.isEmpty()) {
            return false;
        }
        int dayOfWeek = moment.getDayOfWeek().getValue();
        java.time.LocalTime time = moment.toLocalTime();
        return hours.stream().noneMatch(h ->
                h.getDayOfWeek().equals(dayOfWeek)
                        && !time.isBefore(h.getOpenTime())
                        && !time.isAfter(h.getCloseTime()));
    }

    @Override
    @Transactional(readOnly = true)
    public SosResponse getActiveSos(User studentUser) {
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        return supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                        student, RequestSource.STUDENT_SOS, ACTIVE_STATUSES)
                .map(req -> buildSosResponse(req, student))
                .orElse(null);
    }

    @Override
    @Transactional
    public SosResponse cancelActiveSos(User studentUser) {
        return addNote(studentUser, AddSosNoteRequest.builder()
                .content("Sinh viên báo lỡ tay bấm nhầm / hiện đã an toàn")
                .isMisclick(true)
                .build());
    }

    @Override
    @Transactional
    public SosResponse addNote(User studentUser, AddSosNoteRequest request) {
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        SupportRequest activeSos = supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                        student, RequestSource.STUDENT_SOS, ACTIVE_STATUSES)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND, "Không có tín hiệu SOS nào đang hoạt động để gửi ghi chú"));

        if (Boolean.TRUE.equals(request.getIsMisclick())
                && activeSos.getRequestId() != null
                && requestUpdateRepository != null
                && requestUpdateRepository.existsByRequestRequestIdAndContentContaining(activeSos.getRequestId(), MISCLICK_PREFIX)) {
            return buildSosResponse(activeSos, student);
        }

        String rawContent = request.getContent() != null ? request.getContent().trim() : "";
        String noteContent = Boolean.TRUE.equals(request.getIsMisclick())
                ? MISCLICK_PREFIX + " " + (rawContent.isEmpty() ? "Sinh viên báo lỡ tay bấm nhầm / hiện đã an toàn" : rawContent)
                : rawContent;

        // 1. Lưu bản ghi RequestUpdate
        RequestUpdate update = RequestUpdate.builder()
                .request(activeSos)
                .content(noteContent)
                .createdBy(studentUser)
                .build();
        requestUpdateRepository.save(update);

        // 2. Nối vào description của SupportRequest để hiển thị ngay trên danh sách
        String currentDesc = activeSos.getDescription() != null ? activeSos.getDescription() : "";
        String timePrefix = "[" + LocalDateTime.now(effectiveClock()).format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "] ";
        activeSos.setDescription((currentDesc.isEmpty() ? "" : currentDesc + "\n") + timePrefix + noteContent);
        SupportRequest saved = supportRequestRepository.saveAndFlush(activeSos);

        systemLogService.log(studentUser, Boolean.TRUE.equals(request.getIsMisclick()) ? "CANCEL_SOS_MISCLICK" : "ADD_SOS_NOTE",
                "SupportRequest", saved.getRequestId(), LogResult.SUCCESS, noteContent);

        return buildSosResponse(saved, student);
    }

    private SosResponse buildSosResponse(SupportRequest request, Student student) {
        List<EmergencyContact> contacts = emergencyContactRepository.findActiveByStudentId(student.getStudentId());
        EmergencyContact primaryContact = contacts.stream()
                .filter(c -> c.getPriority() == 1 && Boolean.TRUE.equals(c.getIsVerified()))
                .findFirst()
                .orElse(null);

        String contactName = primaryContact != null ? primaryContact.getFullName() : null;
        String contactPhone = primaryContact != null ? primaryContact.getPhoneNumber() : null;
        boolean contactResponded = emergencyAlertRepository != null
                && emergencyAlertRepository.existsByRequestRequestIdAndCanHelpIsNotNullAndDeletedAtIsNull(request.getRequestId());

        // App sinh viên chỉ được ghi "đã báo" khi cảnh báo tới liên hệ chính thật sự giao thành công
        String primaryDelivery = null;
        if (primaryContact != null && emergencyAlertRepository != null) {
            primaryDelivery = emergencyAlertRepository.findActiveContactAlertsWithUserByRequestId(request.getRequestId()).stream()
                    .filter(a -> a.getContact() != null && primaryContact.getContactId().equals(a.getContact().getContactId()))
                    .map(a -> a.getDeliveryStatus() != null ? a.getDeliveryStatus().name() : null)
                    .findFirst()
                    .orElse(null);
        }

        boolean misclickReported = Boolean.TRUE.equals(request.getIsFalseSos())
                || (request.getRequestId() != null
                && requestUpdateRepository != null
                && requestUpdateRepository.existsByRequestRequestIdAndContentContaining(request.getRequestId(), MISCLICK_PREFIX))
                || (request.getDescription() != null && request.getDescription().contains(MISCLICK_PREFIX));

        String nextServiceWindow = null;
        String serviceHoursDisplay = null;
        if (Boolean.TRUE.equals(request.getIsOutOfHours()) && serviceHourRepository != null) {
            List<com.se100.se100backend.entity.ServiceHour> hours = serviceHourRepository.findAllByOrderByDayOfWeekAsc();
            nextServiceWindow = ServiceHoursFormatter.resolveNextServiceWindow(hours, LocalDateTime.now(effectiveClock()));
            serviceHoursDisplay = ServiceHoursFormatter.formatServiceHours(hours);
        }

        return SosResponse.from(request, contactName, contactPhone, contactResponded, primaryDelivery,
                nextServiceWindow, serviceHoursDisplay, misclickReported);
    }

    private String generateSosRequestCode() {
        StringBuilder sb = new StringBuilder("SOS-");
        sb.append(LocalDate.now(effectiveClock()).format(DATE_FORMATTER)).append("-");
        for (int i = 0; i < CODE_RANDOM_LENGTH; i++) {
            int index = secureRandom.nextInt(CODE_ALPHABET.length());
            sb.append(CODE_ALPHABET.charAt(index));
        }
        return sb.toString();
    }
}
