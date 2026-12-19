package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.support.CreateSupportRequest;
import com.se100.se100backend.dto.support.SupportRequestResponse;
import com.se100.se100backend.entity.CounselorRating;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RatingTargetType;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.SeverityLevel;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRatingRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.service.SupportRequestService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupportRequestServiceImpl implements SupportRequestService {

    private final SupportRequestRepository supportRequestRepository;
    private final StudentRepository studentRepository;
    private final SystemLogService systemLogService;
    private CounselorRatingRepository counselorRatingRepository;

    @Autowired(required = false)
    public void setCounselorRatingRepository(CounselorRatingRepository counselorRatingRepository) {
        this.counselorRatingRepository = counselorRatingRepository;
    }

    static final String LOG_ACTION_CREATE = "CREATE_SUPPORT_REQUEST";

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // Loại bỏ ký tự dễ nhầm lẫn như 0/O, 1/I
    private static final int CODE_RANDOM_LENGTH = 6;
    private static final int MAX_CODE_GENERATION_RETRIES = 5;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    @Transactional
    public SupportRequestResponse createRequest(User studentUser, CreateSupportRequest request) {
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        String trimmedDescription = request.getDescription() != null ? request.getDescription().trim() : "";
        if (trimmedDescription.length() < 10) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Mô tả phải có tối thiểu 10 ký tự sau khi loại bỏ khoảng trắng");
        }

        String contactPhone = (request.getContactPhone() != null && !request.getContactPhone().isBlank())
                ? request.getContactPhone().trim()
                : student.getPhoneNumber();

        for (int attempt = 1; attempt <= MAX_CODE_GENERATION_RETRIES; attempt++) {
            String requestCode = generateRequestCode();
            if (supportRequestRepository.existsByRequestCode(requestCode)) {
                continue;
            }

            SupportRequest entity = SupportRequest.builder()
                    .requestCode(requestCode)
                    .student(student)
                    .createdBy(studentUser)
                    .source(RequestSource.NORMAL)
                    .status(RequestStatus.PENDING)
                    .severityLevel(null)
                    .issueGroup(request.getIssueGroup())
                    .description(trimmedDescription)
                    .contactPhone(contactPhone)
                    .build();

            try {
                SupportRequest saved = supportRequestRepository.save(entity);
                log.info("Sinh viên studentId={} đã gửi yêu cầu hỗ trợ mã requestCode={}", student.getStudentId(), saved.getRequestCode());
                // Không ghi mô tả vào nhật ký: nội dung tham vấn là dữ liệu nhạy cảm
                systemLogService.log(studentUser, LOG_ACTION_CREATE, "SupportRequest", saved.getRequestId(),
                        LogResult.SUCCESS, "Gửi yêu cầu hỗ trợ " + saved.getRequestCode());
                return SupportRequestResponse.from(saved);
            } catch (DataIntegrityViolationException e) {
                log.warn("Trùng mã requestCode={} ở lần thử {}, đang sinh lại mã...", requestCode, attempt);
                if (attempt == MAX_CODE_GENERATION_RETRIES) {
                    throw new AppException(ErrorCode.DATA_CONFLICT, "Không thể sinh mã theo dõi duy nhất sau nhiều lần thử. Vui lòng thử lại.");
                }
            }
        }

        throw new AppException(ErrorCode.DATA_CONFLICT, "Không thể tạo yêu cầu hỗ trợ vào lúc này. Vui lòng thử lại.");
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportRequestResponse> listMyRequests(User studentUser) {
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        List<SupportRequest> requests = supportRequestRepository.findAllByStudentAndDeletedAtIsNullOrderByCreatedAtDesc(student);
        Map<Integer, CounselorRating> normalRatings = new HashMap<>();
        Map<Integer, CounselorRating> sosRatings = new HashMap<>();

        if (counselorRatingRepository != null && !requests.isEmpty()) {
            List<Integer> normalIds = requests.stream()
                    .filter(r -> r.getSource() == RequestSource.NORMAL)
                    .map(SupportRequest::getRequestId).toList();
            List<Integer> sosIds = requests.stream()
                    .filter(r -> r.getSource() == RequestSource.STUDENT_SOS)
                    .map(SupportRequest::getRequestId).toList();
            if (!normalIds.isEmpty()) {
                for (CounselorRating cr : counselorRatingRepository.findByStudentAndTargets(
                        student.getStudentId(), RatingTargetType.SUPPORT_REQUEST, normalIds)) {
                    normalRatings.put(cr.getTargetId(), cr);
                }
            }
            if (!sosIds.isEmpty()) {
                for (CounselorRating cr : counselorRatingRepository.findByStudentAndTargets(
                        student.getStudentId(), RatingTargetType.SOS, sosIds)) {
                    sosRatings.put(cr.getTargetId(), cr);
                }
            }
        }

        return requests.stream().map(r -> {
            SupportRequestResponse dto = SupportRequestResponse.from(r);
            boolean isNormal = r.getSource() == RequestSource.NORMAL;
            boolean isStudentSos = r.getSource() == RequestSource.STUDENT_SOS;
            CounselorRating rating = isStudentSos
                    ? sosRatings.get(r.getRequestId())
                    : isNormal ? normalRatings.get(r.getRequestId()) : null;
            boolean eligible = r.getStatus() == RequestStatus.CLOSED
                    && r.getAssignedTo() != null
                    && (isNormal || (isStudentSos && !Boolean.TRUE.equals(r.getIsFalseSos())));
            dto.setCanRate(eligible && rating == null);
            if (rating != null) {
                dto.setMyRatingStars(rating.getStars());
                dto.setMyRatingComment(rating.getComment());
            }
            return dto;
        }).toList();
    }

    private String generateRequestCode() {
        StringBuilder sb = new StringBuilder("YC-");
        sb.append(LocalDate.now(TimeConfig.DEFAULT_ZONE).format(DATE_FORMATTER)).append("-");
        for (int i = 0; i < CODE_RANDOM_LENGTH; i++) {
            int index = secureRandom.nextInt(CODE_ALPHABET.length());
            sb.append(CODE_ALPHABET.charAt(index));
        }
        return sb.toString();
    }
}
