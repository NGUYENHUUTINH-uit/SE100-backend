package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.sos.SosResponse;
import com.se100.se100backend.dto.sos.TriggerSosRequest;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.event.SosAlertTriggeredEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.service.SosService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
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
    private final SystemLogService systemLogService;
    private final ApplicationEventPublisher eventPublisher;

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_RANDOM_LENGTH = 6;
    private static final int MAX_CODE_GENERATION_RETRIES = 5;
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

        // 2. Server debounce 5s: nếu vừa tạo 1 sự kiện SOS chưa đóng trong vòng 5 giây qua thì trả lại sự kiện đó
        LocalDateTime fiveSecondsAgo = LocalDateTime.now().minusSeconds(5);
        Optional<SupportRequest> recentSos = supportRequestRepository.findTopByStudentAndSourceAndCreatedAtAfterOrderByCreatedAtDesc(
                student, RequestSource.STUDENT_SOS, fiveSecondsAgo);
        if (recentSos.isPresent() && recentSos.get().getStatus() != RequestStatus.CLOSED) {
            log.info("Server debounce: Sinh viên studentId={} đã gửi SOS cách đây dưới 5s (requestId={}). Trả lại sự kiện hiện tại.",
                    student.getStudentId(), recentSos.get().getRequestId());
            return buildSosResponse(recentSos.get(), student);
        }

        // 3. Chuẩn bị thông tin tạo mới sự kiện SOS
        for (int attempt = 1; attempt <= MAX_CODE_GENERATION_RETRIES; attempt++) {
            String requestCode = generateSosRequestCode();
            if (supportRequestRepository.existsByRequestCode(requestCode)) {
                continue;
            }

            LocalDateTime clientTriggerTime = request.getTriggeredAt() != null
                    ? request.getTriggeredAt()
                    : LocalDateTime.now();

            SupportRequest entity = SupportRequest.builder()
                    .requestCode(requestCode)
                    .idempotencyKey(request.getIdempotencyKey())
                    .student(student)
                    .createdBy(studentUser)
                    .source(RequestSource.STUDENT_SOS)
                    .status(RequestStatus.PENDING)
                    .latitude(request.getLatitude())
                    .longitude(request.getLongitude())
                    .triggeredAt(clientTriggerTime)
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
                // Bắt xung đột idempotencyKey đồng thời từ nhiều luồng
                log.warn("Xung đột khóa đồng thời khi lưu SOS cho studentId={}, thử tìm lại bản ghi cũ",
                        student.getStudentId());
                Optional<SupportRequest> concurrentSaved = supportRequestRepository.findByStudentAndIdempotencyKey(
                        student, request.getIdempotencyKey());
                if (concurrentSaved.isPresent()) {
                    return buildSosResponse(concurrentSaved.get(), student);
                }
                if (attempt == MAX_CODE_GENERATION_RETRIES) {
                    throw new AppException(ErrorCode.DATA_CONFLICT,
                            "Không thể hoàn tất gửi SOS do xung đột dữ liệu. Vui lòng thử lại.");
                }
            }
        }

        throw new AppException(ErrorCode.DATA_CONFLICT, "Không thể tạo sự kiện SOS vào lúc này. Vui lòng thử lại.");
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
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        SupportRequest activeSos = supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                        student, RequestSource.STUDENT_SOS, ACTIVE_STATUSES)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không có tín hiệu SOS nào đang hoạt động để hủy"));

        activeSos.setStatus(RequestStatus.CLOSED);
        String currentDesc = activeSos.getDescription() != null ? activeSos.getDescription() : "";
        activeSos.setDescription((currentDesc + " [Sinh viên đã xác nhận an toàn]").trim());
        SupportRequest saved = supportRequestRepository.save(activeSos);

        systemLogService.log(studentUser, "CANCEL_SOS", "SupportRequest",
                saved.getRequestId(), LogResult.SUCCESS, "Sinh viên chủ động hủy/đóng tín hiệu SOS");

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

        return SosResponse.from(request, contactName, contactPhone);
    }

    private String generateSosRequestCode() {
        StringBuilder sb = new StringBuilder("SOS-");
        sb.append(LocalDate.now().format(DATE_FORMATTER)).append("-");
        for (int i = 0; i < CODE_RANDOM_LENGTH; i++) {
            int index = secureRandom.nextInt(CODE_ALPHABET.length());
            sb.append(CODE_ALPHABET.charAt(index));
        }
        return sb.toString();
    }
}
