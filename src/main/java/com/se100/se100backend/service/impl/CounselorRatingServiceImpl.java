package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.rating.CounselorRatingSummaryResponse;
import com.se100.se100backend.dto.rating.RatingItemResponse;
import com.se100.se100backend.dto.rating.SubmitRatingRequest;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.CounselorRatingService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class CounselorRatingServiceImpl implements CounselorRatingService {

    static final String ACTION_SUBMIT = "RATING_SUBMIT";

    private final CounselorRatingRepository ratingRepository;
    private final StudentRepository studentRepository;
    private final CounselorRepository counselorRepository;
    private final AppointmentRepository appointmentRepository;
    private final SupportRequestRepository supportRequestRepository;
    private final UserAvatarService userAvatarService;
    private final SystemLogService systemLogService;

    @Override
    @Transactional
    public RatingItemResponse submitRating(User studentUser, SubmitRatingRequest request) {
        if (studentUser.getRole() != UserRole.STUDENT) {
            throw new AppException(ErrorCode.STUDENT_ONLY);
        }
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_NOT_FOUND));

        Counselor counselor = resolveEligibleCounselor(student.getStudentId(), request.getTargetType(), request.getTargetId());

        if (ratingRepository.existsByStudentStudentIdAndTargetTypeAndTargetIdAndDeletedAtIsNull(
                student.getStudentId(), request.getTargetType(), request.getTargetId())) {
            throw new AppException(ErrorCode.RATING_ALREADY_SUBMITTED);
        }

        String comment = (request.getComment() != null && !request.getComment().isBlank())
                ? request.getComment().trim()
                : null;

        CounselorRating saved;
        try {
            saved = ratingRepository.saveAndFlush(CounselorRating.builder()
                    .student(student)
                    .counselor(counselor)
                    .targetType(request.getTargetType())
                    .targetId(request.getTargetId())
                    .stars(request.getStars())
                    .comment(comment)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(ErrorCode.RATING_ALREADY_SUBMITTED);
        }

        systemLogService.log(studentUser, ACTION_SUBMIT, "Counselor_Ratings", saved.getRatingId(), LogResult.SUCCESS,
                "target=" + request.getTargetType() + ":" + request.getTargetId() + ", stars=" + request.getStars());

        String studentAvatar = userAvatarService.resolveAvatarUrl(student.getStudentId());
        return toItem(saved, studentAvatar);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RatingItemResponse> getMyRatings(User studentUser) {
        if (studentUser.getRole() != UserRole.STUDENT) {
            throw new AppException(ErrorCode.STUDENT_ONLY);
        }
        String studentAvatar = userAvatarService.resolveAvatarUrl(studentUser.getUserId());
        return ratingRepository.findAllByStudentId(studentUser.getUserId()).stream()
                .map(r -> toItem(r, studentAvatar))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CounselorRatingSummaryResponse getMyCounselorRatings(User counselorUser) {
        Counselor counselor = counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
        return buildSummary(counselor);
    }

    @Override
    @Transactional(readOnly = true)
    public CounselorRatingSummaryResponse getCounselorRatingsForAdmin(Integer counselorId) {
        Counselor counselor = counselorRepository.findById(counselorId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
        return buildSummary(counselor);
    }

    private Counselor resolveEligibleCounselor(Integer studentId, RatingTargetType targetType, Integer targetId) {
        return switch (targetType) {
            case APPOINTMENT -> {
                Appointment ap = appointmentRepository.findById(targetId)
                        .filter(a -> a.getDeletedAt() == null)
                        .orElseThrow(() -> new AppException(ErrorCode.RATING_NOT_ELIGIBLE));
                if (!studentId.equals(ap.getStudent().getStudentId()) || ap.getStatus() != AppointmentStatus.COMPLETED) {
                    throw new AppException(ErrorCode.RATING_NOT_ELIGIBLE,
                            "Chỉ có thể đánh giá sau khi buổi tham vấn đã hoàn thành");
                }
                yield ap.getSubstituteCounselor() != null ? ap.getSubstituteCounselor() : ap.getCounselor();
            }
            case SUPPORT_REQUEST -> {
                SupportRequest req = supportRequestRepository.findById(targetId)
                        .filter(r -> r.getDeletedAt() == null)
                        .orElseThrow(() -> new AppException(ErrorCode.RATING_NOT_ELIGIBLE));
                if (!studentId.equals(req.getStudent().getStudentId())
                        || req.getSource() != RequestSource.NORMAL
                        || req.getStatus() != RequestStatus.CLOSED
                        || req.getAssignedTo() == null) {
                    throw new AppException(ErrorCode.RATING_NOT_ELIGIBLE,
                            "Chỉ có thể đánh giá yêu cầu hỗ trợ đã hoàn tất và có chuyên viên phụ trách");
                }
                yield req.getAssignedTo();
            }
            case SOS -> {
                SupportRequest sos = supportRequestRepository.findById(targetId)
                        .filter(r -> r.getDeletedAt() == null)
                        .orElseThrow(() -> new AppException(ErrorCode.RATING_NOT_ELIGIBLE));
                if (!studentId.equals(sos.getStudent().getStudentId())
                        || sos.getSource() != RequestSource.STUDENT_SOS
                        || sos.getStatus() != RequestStatus.CLOSED
                        || sos.getAssignedTo() == null
                        || Boolean.TRUE.equals(sos.getIsFalseSos())) {
                    throw new AppException(ErrorCode.RATING_NOT_ELIGIBLE,
                            "Chỉ có thể đánh giá sự kiện SOS đã được hỗ trợ hoàn tất (không phải bấm nhầm)");
                }
                yield sos.getAssignedTo();
            }
        };
    }

    private CounselorRatingSummaryResponse buildSummary(Counselor counselor) {
        List<CounselorRating> rows = ratingRepository.findAllByCounselorIdWithStudent(counselor.getCounselorId());
        Map<Integer, Long> dist = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            dist.put(star, 0L);
        }
        long total = rows.size();
        long sum = 0;
        Set<Integer> studentIds = new HashSet<>();
        for (CounselorRating r : rows) {
            sum += r.getStars();
            dist.merge(r.getStars(), 1L, Long::sum);
            studentIds.add(r.getStudent().getStudentId());
        }
        Double avg = total == 0 ? null : Math.round((sum * 10.0) / total) / 10.0;
        Map<Integer, String> avatars = userAvatarService.resolveAvatarUrls(studentIds);

        List<RatingItemResponse> items = rows.stream()
                .map(r -> toItem(r, avatars.get(r.getStudent().getStudentId())))
                .toList();

        return CounselorRatingSummaryResponse.builder()
                .counselorId(counselor.getCounselorId())
                .counselorName(counselor.getFullName())
                .averageRating(avg)
                .ratingCount(total)
                .distribution(dist)
                .items(items)
                .build();
    }

    private static RatingItemResponse toItem(CounselorRating r, String studentAvatarUrl) {
        Student s = r.getStudent();
        Counselor c = r.getCounselor();
        return RatingItemResponse.builder()
                .ratingId(r.getRatingId())
                .studentId(s.getStudentId())
                .studentName(s.getFullName())
                .studentCode(s.getStudentCode())
                .studentAvatarUrl(studentAvatarUrl)
                .counselorId(c.getCounselorId())
                .counselorName(c.getFullName())
                .targetType(r.getTargetType())
                .targetId(r.getTargetId())
                .stars(r.getStars())
                .comment(r.getComment())
                .createdAt(r.getCreatedAt())
                .build();
    }
}
