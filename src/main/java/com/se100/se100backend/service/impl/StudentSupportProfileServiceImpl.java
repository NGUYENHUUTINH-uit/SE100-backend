package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.supportprofile.StudentActiveSupportProfileResponse;
import com.se100.se100backend.entity.CounselingSession;
import com.se100.se100backend.entity.SessionNoteVersion;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselingSessionRepository;
import com.se100.se100backend.repository.SessionNoteVersionRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import com.se100.se100backend.service.StudentSupportProfileService;
import com.se100.se100backend.service.UserAvatarService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class StudentSupportProfileServiceImpl implements StudentSupportProfileService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final StudentRepository studentRepository;
    private final SupportProfileRepository supportProfileRepository;
    private final CounselingSessionRepository counselingSessionRepository;
    private final SessionNoteVersionRepository sessionNoteVersionRepository;
    private UserAvatarService userAvatarService;

    @Autowired(required = false)
    public void setUserAvatarService(UserAvatarService userAvatarService) {
        this.userAvatarService = userAvatarService;
    }

    @Override
    @Transactional(readOnly = true)
    public StudentActiveSupportProfileResponse getActiveProfile(User studentUser) {
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_NOT_FOUND));

        // Luôn lấy danh sách hướng dẫn tham vấn được chia sẻ (US18, FR-24) ngay cả khi hồ sơ đã đóng (CLOSED)
        List<CounselingSession> sessions = counselingSessionRepository.findAllActiveByStudentId(student.getStudentId());
        List<Integer> sessionIds = sessions.stream().map(CounselingSession::getSessionId).toList();

        Map<Integer, SessionNoteVersion> latestNotes = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            List<SessionNoteVersion> allNotes = sessionNoteVersionRepository.findAllBySessionIdsWithDetails(sessionIds);
            for (SessionNoteVersion note : allNotes) {
                latestNotes.putIfAbsent(note.getSession().getSessionId(), note);
            }
        }

        List<StudentActiveSupportProfileResponse.CounselorGuidanceDto> guidances = new ArrayList<>();
        for (CounselingSession cs : sessions) {
            SessionNoteVersion note = latestNotes.get(cs.getSessionId());
            if (note != null && note.getSharedInstructions() != null && !note.getSharedInstructions().isBlank()) {
                guidances.add(StudentActiveSupportProfileResponse.CounselorGuidanceDto.builder()
                        .id("gd-" + cs.getSessionId())
                        .sessionTitle("BUỔI " + cs.getSessionTime().format(DATE_FMT))
                        .isShared(true)
                        .adviceText(note.getSharedInstructions())
                        .nextAppointmentInfo(note.getNextAppointmentDate() != null
                                ? note.getNextAppointmentDate().format(DATE_TIME_FMT)
                                : null)
                        .build());
            }
        }

        Optional<SupportProfile> profileOpt = supportProfileRepository.findLatestByStudentId(student.getStudentId());
        if (profileOpt.isEmpty()) {
            return StudentActiveSupportProfileResponse.builder()
                    .hasActiveProfile(false)
                    .guidances(guidances)
                    .build();
        }

        SupportProfile profile = profileOpt.get();
        boolean isActive = profile.getStatus() == ProfileStatus.IN_PROGRESS;

        Integer counselorId = profile.getAssignedCounselor().getCounselorId();
        return StudentActiveSupportProfileResponse.builder()
                .hasActiveProfile(isActive)
                .profileId(profile.getProfileId())
                .counselorName(profile.getAssignedCounselor().getFullName())
                .counselorAvatarUrl(userAvatarService != null ? userAvatarService.resolveAvatarUrl(counselorId) : null)
                .assignedDate(profile.getReceivedDate().format(DATE_FMT))
                .status(isActive ? "Đang hỗ trợ" : "Đã hoàn thành")
                .summary(profile.getSummary())
                .guidances(guidances)
                .build();
    }
}
