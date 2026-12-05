package com.se100.se100backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.report.*;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.ReportService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReportController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class ReportControllerSecurityTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean private ReportService reportService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private RequestPostProcessor as(UserRole role) {
        int id = switch (role) {
            case ADMIN -> 1;
            case COUNSELOR -> 2;
            case STUDENT -> 3;
            case CONTACT -> 4;
        };
        User user = User.builder()
                .userId(id)
                .username("user_" + role.name().toLowerCase())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        return authentication(new UsernamePasswordAuthenticationToken(
                user,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        ));
    }

    @Test
    void unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/reports/support-demand")
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-12-05"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/reports/appointments")
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-12-05"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/reports/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/reports/counselors"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentAndContact_forbiddenAndLoggedDenied() throws Exception {
        for (UserRole forbiddenRole : List.of(UserRole.STUDENT, UserRole.CONTACT)) {
            mockMvc.perform(get("/api/v1/reports/support-demand")
                            .param("periodFrom", "2026-11-01")
                            .param("periodTo", "2026-12-05")
                            .with(as(forbiddenRole)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/v1/reports/appointments")
                            .param("periodFrom", "2026-11-01")
                            .param("periodTo", "2026-12-05")
                            .with(as(forbiddenRole)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/v1/reports/counselors")
                            .with(as(forbiddenRole)))
                    .andExpect(status().isForbidden());

            CreateReportExportRequest req = CreateReportExportRequest.builder()
                    .reportType(ReportType.SUPPORT_DEMAND)
                    .periodFrom(LocalDate.of(2026, 11, 1))
                    .periodTo(LocalDate.of(2026, 12, 5))
                    .format(ReportFormat.PDF)
                    .build();
            mockMvc.perform(post("/api/v1/reports/exports")
                            .with(as(forbiddenRole))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden());
        }

        verify(systemLogService, org.mockito.Mockito.times(8))
                .log(any(), eq("ACCESS_DENIED"), eq(null), eq(null), eq(LogResult.DENIED), any());
    }

    @Test
    void counselorAndAdmin_getSupportDemand_allowedAndNoPii() throws Exception {
        SupportDemandReportResponse stub = SupportDemandReportResponse.builder()
                .meta(ReportMetaDto.builder()
                        .reportType(ReportType.SUPPORT_DEMAND)
                        .periodFrom(LocalDate.of(2026, 11, 1))
                        .periodTo(LocalDate.of(2026, 12, 5))
                        .generatedAt(LocalDateTime.of(2026, 12, 5, 13, 50))
                        .generatedBy("ThS. Lan")
                        .minAggregationThreshold(5)
                        .build())
                .uniqueStudents(4)
                .totalRequests(8)
                .completedSurveys(1)
                .byIssueGroup(List.of(
                        AggregatedCellDto.builder().code("ACADEMIC").label("Học tập").suppressed(true).build()
                ))
                .suppressedGroupCount(1)
                .build();

        when(reportService.getSupportDemandReport(any(), eq(LocalDate.of(2026, 11, 1)), eq(LocalDate.of(2026, 12, 5))))
                .thenReturn(stub);

        for (UserRole role : List.of(UserRole.COUNSELOR, UserRole.ADMIN)) {
            mockMvc.perform(get("/api/v1/reports/support-demand")
                            .param("periodFrom", "2026-11-01")
                            .param("periodTo", "2026-12-05")
                            .with(as(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.uniqueStudents").value(4))
                    .andExpect(jsonPath("$.data.totalRequests").value(8))
                    .andExpect(content().string(not(containsString("studentCode"))))
                    .andExpect(content().string(not(containsString("studentName"))))
                    .andExpect(content().string(not(containsString("studentId"))))
                    .andExpect(content().string(not(containsString("score"))));
        }
    }

    @Test
    void counselorAndAdmin_getAppointmentsAndExport_allowed() throws Exception {
        AppointmentsReportResponse apptStub = AppointmentsReportResponse.builder()
                .meta(ReportMetaDto.builder()
                        .reportType(ReportType.APPOINTMENTS)
                        .periodFrom(LocalDate.of(2026, 11, 1))
                        .periodTo(LocalDate.of(2026, 12, 5))
                        .generatedAt(LocalDateTime.of(2026, 12, 5, 13, 50))
                        .generatedBy("admin")
                        .build())
                .totalAppointments(7)
                .byStatus(Map.of(AppointmentStatus.COMPLETED, 2L))
                .byMonth(List.of(MonthlyAppointmentsBucketDto.builder()
                        .month("2026-11").label("Thg 11/2026").total(7)
                        .byStatus(Map.of(AppointmentStatus.COMPLETED, 2L)).build()))
                .byCounselor(List.of())
                .availableCounselors(List.of())
                .build();
        when(reportService.getAppointmentsReport(any(), any(), any(), any())).thenReturn(apptStub);

        mockMvc.perform(get("/api/v1/reports/appointments")
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-12-05")
                        .with(as(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAppointments").value(7))
                .andExpect(jsonPath("$.data.byMonth[0].month").value("2026-11"));

        CreateReportExportRequest exportReq = CreateReportExportRequest.builder()
                .reportType(ReportType.APPOINTMENTS)
                .periodFrom(LocalDate.of(2026, 11, 1))
                .periodTo(LocalDate.of(2026, 12, 5))
                .format(ReportFormat.PDF)
                .build();
        when(reportService.recordExport(any(), any())).thenReturn(ReportExportResponse.builder()
                .exportId(101)
                .reportType(ReportType.APPOINTMENTS)
                .format(ReportFormat.PDF)
                .exportedBy("user_counselor")
                .build());

        mockMvc.perform(post("/api/v1/reports/exports")
                        .with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(exportReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.exportId").value(101));

        when(reportService.listActiveCounselors()).thenReturn(List.of(
                CounselorOptionDto.builder().counselorId(7).fullName("ThS. Tran Minh Tam").build()
        ));
        for (UserRole role : List.of(UserRole.COUNSELOR, UserRole.ADMIN)) {
            mockMvc.perform(get("/api/v1/reports/counselors").with(as(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].counselorId").value(7));
        }
    }

    @Test
    void invalidPeriodOrRestrictedExport_returnsBadRequestOrForbidden() throws Exception {
        when(reportService.getSupportDemandReport(any(), any(), any()))
                .thenThrow(new AppException(ErrorCode.REPORT_PERIOD_INVALID));

        mockMvc.perform(get("/api/v1/reports/support-demand")
                        .param("periodFrom", "2026-12-10")
                        .param("periodTo", "2026-12-01")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.REPORT_PERIOD_INVALID.getCode()));

        when(reportService.recordExport(any(), any())).thenThrow(new AccessDeniedException("Restricted"));
        CreateReportExportRequest restrictedReq = CreateReportExportRequest.builder()
                .reportType(ReportType.ACTIVE_PROFILES)
                .periodFrom(LocalDate.of(2026, 11, 1))
                .periodTo(LocalDate.of(2026, 12, 5))
                .format(ReportFormat.PDF)
                .build();
        mockMvc.perform(post("/api/v1/reports/exports")
                        .with(as(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(restrictedReq)))
                .andExpect(status().isForbidden());
    }
}
