package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.report.ActiveProfileRowDto;
import com.se100.se100backend.dto.report.ActiveProfilesReportResponse;
import com.se100.se100backend.dto.report.ReportMetaDto;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.ReportType;
import com.se100.se100backend.repository.CounselingSessionRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.SupportPlanRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import com.se100.se100backend.service.ActiveProfilesReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ActiveProfilesReportServiceImpl implements ActiveProfilesReportService {

    static final int DUE_SOON_DAYS = 7;
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final SupportProfileRepository supportProfileRepository;
    private final CounselingSessionRepository counselingSessionRepository;
    private final SupportPlanRepository supportPlanRepository;
    private final CounselorRepository counselorRepository;

    /** Cho phép test cố định "hôm nay" */
    Clock clock = Clock.system(ZONE_VN);

    @Override
    @Transactional(readOnly = true)
    public ActiveProfilesReportResponse getReport(User counselor) {
        LocalDate today = LocalDate.now(clock);
        // FR-50 / NFR-03: chỉ hồ sơ của chính chuyên viên (CounselorID = UserID)
        List<SupportProfile> profiles = supportProfileRepository
                .findAllByCounselorIdAndStatusWithDetails(counselor.getUserId(), ProfileStatus.IN_PROGRESS);

        Map<Integer, LocalDateTime> lastSession = new HashMap<>();
        Map<Integer, LocalDate> nextFollowUp = new HashMap<>();
        if (!profiles.isEmpty()) {
            List<Integer> ids = profiles.stream().map(SupportProfile::getProfileId).toList();
            for (Object[] row : counselingSessionRepository.findLastSessionTimeByProfileIds(ids)) {
                lastSession.put(((Number) row[0]).intValue(), (LocalDateTime) row[1]);
            }
            for (Object[] row : supportPlanRepository.findLatestFollowUpByProfileIds(ids)) {
                if (row[1] != null) {
                    nextFollowUp.put(((Number) row[0]).intValue(), (LocalDate) row[1]);
                }
            }
        }

        List<ActiveProfileRowDto> rows = profiles.stream()
                .map(p -> {
                    LocalDate followUp = nextFollowUp.get(p.getProfileId());
                    return ActiveProfileRowDto.builder()
                            .profileId(p.getProfileId())
                            .studentCode(p.getStudent().getStudentCode())
                            .studentName(p.getStudent().getFullName())
                            .receivedDate(p.getReceivedDate())
                            .assignedCounselor(p.getAssignedCounselor().getFullName())
                            .lastSupportAt(lastSession.get(p.getProfileId()))
                            .nextFollowUpDate(followUp)
                            .followUpOverdue(followUp != null && followUp.isBefore(today))
                            .build();
                })
                // Cần chú ý trước: quá hạn theo dõi, rồi lịch theo dõi gần nhất, hồ sơ chưa có lịch xếp cuối
                .sorted(Comparator.comparing(ActiveProfileRowDto::isFollowUpOverdue).reversed()
                        .thenComparing(ActiveProfileRowDto::getNextFollowUpDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(ActiveProfileRowDto::getReceivedDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        LocalDate dueLimit = today.plusDays(DUE_SOON_DAYS - 1L);
        return ActiveProfilesReportResponse.builder()
                .meta(ReportMetaDto.builder()
                        .reportType(ReportType.ACTIVE_PROFILES)
                        .periodTo(today)
                        .generatedAt(LocalDateTime.now(clock))
                        .generatedBy(counselorRepository.findById(counselor.getUserId())
                                .map(Counselor::getFullName)
                                .filter(name -> !name.isBlank())
                                .orElse(counselor.getUsername()))
                        .build())
                .totalActive(rows.size())
                .withoutSession(rows.stream().filter(r -> r.getLastSupportAt() == null).count())
                .overdueFollowUps(rows.stream().filter(ActiveProfileRowDto::isFollowUpOverdue).count())
                .dueWithin7Days(rows.stream()
                        .filter(r -> r.getNextFollowUpDate() != null
                                && !r.getNextFollowUpDate().isBefore(today)
                                && !r.getNextFollowUpDate().isAfter(dueLimit))
                        .count())
                .profiles(rows)
                .build();
    }
}
