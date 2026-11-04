package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.consent.ConsentStatusResponse;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.StudentConsent;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentAction;
import com.se100.se100backend.enums.ConsentScope;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.repository.StudentConsentRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StudentConsentServiceImplTest {

    private StudentConsentRepository consentRepository;
    private SystemLogService systemLogService;
    private StudentConsentServiceImpl service;
    private final User student = User.builder().userId(10).build();

    @BeforeEach
    void setUp() {
        consentRepository = mock(StudentConsentRepository.class);
        StudentRepository studentRepository = mock(StudentRepository.class);
        systemLogService = mock(SystemLogService.class);
        service = new StudentConsentServiceImpl(consentRepository, studentRepository, systemLogService);
        when(studentRepository.getReferenceById(10)).thenReturn(Student.builder().studentId(10).build());
        when(consentRepository.save(any())).thenAnswer(inv -> {
            StudentConsent c = inv.getArgument(0);
            c.setConsentedAt(LocalDateTime.now());
            return c;
        });
    }

    private StudentConsent consent(ConsentScope scope, ConsentAction action) {
        return StudentConsent.builder().scopeType(scope).action(action).consentedAt(LocalDateTime.now()).build();
    }

    @Test
    void grant_insertsOnlyScopesNotCurrentlyGranted() {
        // Mới nhất trước: DATA_PURPOSE đang đồng ý, WORKING_HOURS vừa bị thu hồi
        when(consentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(10)).thenReturn(List.of(
                consent(ConsentScope.WORKING_HOURS, ConsentAction.REVOKED),
                consent(ConsentScope.DATA_PURPOSE, ConsentAction.GRANTED)));

        List<ConsentStatusResponse> status = service.grant(student, EnumSet.allOf(ConsentScope.class), "v1");

        ArgumentCaptor<StudentConsent> saved = ArgumentCaptor.forClass(StudentConsent.class);
        verify(consentRepository, times(3)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(StudentConsent::getScopeType)
                .containsExactly(ConsentScope.WORKING_HOURS, ConsentScope.PROFILE_VIEWERS, ConsentScope.ALERT_CONDITIONS);
        assertThat(saved.getAllValues()).allSatisfy(c -> {
            assertThat(c.getAction()).isEqualTo(ConsentAction.GRANTED);
            assertThat(c.getPolicyVersion()).isEqualTo("v1");
        });
        assertThat(status).hasSize(4).allMatch(ConsentStatusResponse::isGranted);
        verify(systemLogService).log(eq(student), eq(StudentConsentServiceImpl.ACTION_CONSENT_GRANT), eq("Students"), eq(10),
                eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void grant_isIdempotent() {
        when(consentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(10))
                .thenReturn(List.of(consent(ConsentScope.DATA_PURPOSE, ConsentAction.GRANTED)));

        service.grant(student, Set.of(ConsentScope.DATA_PURPOSE), null);

        verify(consentRepository, never()).save(any());
        verifyNoInteractions(systemLogService);
    }

    @Test
    void getStatus_listsAllFourScopes() {
        when(consentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(10))
                .thenReturn(List.of(consent(ConsentScope.ALERT_CONDITIONS, ConsentAction.GRANTED)));

        assertThat(service.getStatus(student))
                .extracting(ConsentStatusResponse::getScope, ConsentStatusResponse::isGranted)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(ConsentScope.DATA_PURPOSE, false),
                        org.assertj.core.groups.Tuple.tuple(ConsentScope.WORKING_HOURS, false),
                        org.assertj.core.groups.Tuple.tuple(ConsentScope.PROFILE_VIEWERS, false),
                        org.assertj.core.groups.Tuple.tuple(ConsentScope.ALERT_CONDITIONS, true));
    }
}
