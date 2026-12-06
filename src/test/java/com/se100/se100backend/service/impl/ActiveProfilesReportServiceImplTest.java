package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.report.ActiveProfilesReportResponse;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.ReportType;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.repository.CounselingSessionRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.SupportPlanRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActiveProfilesReportServiceImplTest {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

    private SupportProfileRepository supportProfileRepository;
    private CounselingSessionRepository counselingSessionRepository;
    private SupportPlanRepository supportPlanRepository;
    private CounselorRepository counselorRepository;
    private ActiveProfilesReportServiceImpl service;

    private final User counselorUser = User.builder().userId(2).username("cv01")
            .role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
    private final Counselor counselor = Counselor.builder().counselorId(2).fullName("ThS. Lê Minh").build();

    @BeforeEach
    void setUp() {
        supportProfileRepository = mock(SupportProfileRepository.class);
        counselingSessionRepository = mock(CounselingSessionRepository.class);
        supportPlanRepository = mock(SupportPlanRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        service = new ActiveProfilesReportServiceImpl(supportProfileRepository, counselingSessionRepository,
                supportPlanRepository, counselorRepository);
        service.clock = Clock.fixed(TODAY.atTime(9, 0).atZone(VN).toInstant(), VN);
        when(counselorRepository.findById(2)).thenReturn(Optional.of(counselor));
    }

    private SupportProfile profile(int id, String code, LocalDate received) {
        return SupportProfile.builder().profileId(id).receivedDate(received).assignedCounselor(counselor)
                .student(Student.builder().studentCode(code).fullName("SV " + code).build()).build();
    }

    @Test
    void listsOwnActiveProfilesWithLastSessionAndFollowUp_overdueFirst() {
        SupportProfile noPlan = profile(1, "24520101", LocalDate.of(2026, 11, 1));
        SupportProfile dueSoon = profile(2, "24520102", LocalDate.of(2026, 11, 5));
        SupportProfile overdue = profile(3, "24520103", LocalDate.of(2026, 11, 10));
        when(supportProfileRepository.findAllByCounselorIdAndStatusWithDetails(2, ProfileStatus.IN_PROGRESS))
                .thenReturn(List.of(noPlan, dueSoon, overdue));
        when(counselingSessionRepository.findLastSessionTimeByProfileIds(anyCollection())).thenReturn(List.of(
                new Object[]{2, LocalDateTime.of(2026, 12, 1, 14, 0)},
                new Object[]{3, LocalDateTime.of(2026, 11, 20, 9, 30)}));
        when(supportPlanRepository.findLatestFollowUpByProfileIds(anyCollection())).thenReturn(List.of(
                new Object[]{2, TODAY.plusDays(3)},
                new Object[]{3, TODAY.minusDays(2)}));

        ActiveProfilesReportResponse report = service.getReport(counselorUser);

        assertThat(report.getTotalActive()).isEqualTo(3);
        assertThat(report.getWithoutSession()).isEqualTo(1);
        assertThat(report.getOverdueFollowUps()).isEqualTo(1);
        assertThat(report.getDueWithin7Days()).isEqualTo(1);
        assertThat(report.getProfiles()).extracting("profileId").containsExactly(3, 2, 1);
        assertThat(report.getProfiles().get(0).isFollowUpOverdue()).isTrue();
        assertThat(report.getProfiles().get(1).getLastSupportAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 14, 0));
        assertThat(report.getProfiles().get(2).getNextFollowUpDate()).isNull();
        assertThat(report.getProfiles().get(2).getLastSupportAt()).isNull();
        assertThat(report.getProfiles().get(0).getAssignedCounselor()).isEqualTo("ThS. Lê Minh");
        assertThat(report.getMeta().getReportType()).isEqualTo(ReportType.ACTIVE_PROFILES);
        assertThat(report.getMeta().getGeneratedBy()).isEqualTo("ThS. Lê Minh");
    }

    @Test
    void followUpTodayCountsAsDueNotOverdue() {
        when(supportProfileRepository.findAllByCounselorIdAndStatusWithDetails(2, ProfileStatus.IN_PROGRESS))
                .thenReturn(List.of(profile(5, "24520105", TODAY.minusDays(1))));
        when(counselingSessionRepository.findLastSessionTimeByProfileIds(anyCollection())).thenReturn(List.of());
        when(supportPlanRepository.findLatestFollowUpByProfileIds(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{5, TODAY}));

        ActiveProfilesReportResponse report = service.getReport(counselorUser);

        assertThat(report.getOverdueFollowUps()).isZero();
        assertThat(report.getDueWithin7Days()).isEqualTo(1);
    }

    @Test
    void noActiveProfiles_returnsEmptyWithoutExtraQueries() {
        when(supportProfileRepository.findAllByCounselorIdAndStatusWithDetails(2, ProfileStatus.IN_PROGRESS))
                .thenReturn(List.of());

        ActiveProfilesReportResponse report = service.getReport(counselorUser);

        assertThat(report.getTotalActive()).isZero();
        assertThat(report.getProfiles()).isEmpty();
        verify(counselingSessionRepository, never()).findLastSessionTimeByProfileIds(anyCollection());
        verify(supportPlanRepository, never()).findLatestFollowUpByProfileIds(anyCollection());
    }
}
