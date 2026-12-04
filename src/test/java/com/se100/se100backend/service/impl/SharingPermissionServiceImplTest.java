package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.entity.ConsentHistory;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentAction;
import com.se100.se100backend.enums.DeliveryStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.ConsentHistoryRepository;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.service.ContactInvitationService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SharingPermissionServiceImplTest {

    private EmergencyContactRepository contactRepository;
    private ConsentHistoryRepository consentHistoryRepository;
    private EmergencyAlertRepository emergencyAlertRepository;
    private StudentRepository studentRepository;
    private SystemLogService systemLogService;
    private ContactInvitationService contactInvitationService;
    private SharingPermissionServiceImpl service;

    private final User studentUser = User.builder().userId(10).username("sv01").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
    private final Student student = Student.builder().studentId(10).fullName("Trần Thị B").build();
    private final User contactUser = User.builder().userId(20).username("+84912345678").role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();

    @BeforeEach
    void setUp() {
        contactRepository = mock(EmergencyContactRepository.class);
        consentHistoryRepository = mock(ConsentHistoryRepository.class);
        emergencyAlertRepository = mock(EmergencyAlertRepository.class);
        studentRepository = mock(StudentRepository.class);
        systemLogService = mock(SystemLogService.class);
        contactInvitationService = mock(ContactInvitationService.class);
        service = new SharingPermissionServiceImpl(contactRepository, consentHistoryRepository,
                emergencyAlertRepository, studentRepository, systemLogService, contactInvitationService);
        when(studentRepository.getReferenceById(10)).thenReturn(student);
    }

    private EmergencyContact contact(int id, Student owner, User user, boolean permission) {
        EmergencyContact contact = EmergencyContact.builder().contactId(id).student(owner).user(user)
                .phoneNumber("+84912345678").priority(1).fullName("Người " + id)
                .isVerified(user != null).alertPermission(permission).build();
        contact.setCreatedAt(LocalDateTime.now().minusHours(1));
        when(contactRepository.findById(id)).thenReturn(Optional.of(contact));
        return contact;
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(expected);
    }

    @Test
    void grant_setsPermissionAndRecordsHistory() {
        EmergencyContact contact = contact(5, student, contactUser, false);

        ContactInvitationResponse response = service.setAlertPermission(studentUser, 5, true);

        assertThat(contact.getAlertPermission()).isTrue();
        assertThat(response.getAlertPermission()).isTrue();
        ArgumentCaptor<ConsentHistory> history = ArgumentCaptor.forClass(ConsentHistory.class);
        verify(consentHistoryRepository).save(history.capture());
        assertThat(history.getValue().getAction()).isEqualTo(ConsentAction.GRANTED);
        assertThat(history.getValue().getActionBy()).isSameAs(studentUser);
        assertThat(history.getValue().getContact()).isSameAs(contact);
        verify(emergencyAlertRepository, never()).cancelPendingForContact(any(), any(), any(), any());
        verify(systemLogService).log(studentUser, SharingPermissionServiceImpl.ACTION_GRANT, "Emergency_Contacts", 5,
                LogResult.SUCCESS, null);
    }

    @Test
    void revoke_cancelsPendingAlertsAndRecordsHistory() {
        EmergencyContact contact = contact(5, student, contactUser, true);
        when(emergencyAlertRepository.cancelPendingForContact(eq(5), eq(DeliveryStatus.PENDING),
                eq(DeliveryStatus.CANCELLED), any())).thenReturn(2);

        service.setAlertPermission(studentUser, 5, false);

        assertThat(contact.getAlertPermission()).isFalse();
        ArgumentCaptor<ConsentHistory> history = ArgumentCaptor.forClass(ConsentHistory.class);
        verify(consentHistoryRepository).save(history.capture());
        assertThat(history.getValue().getAction()).isEqualTo(ConsentAction.REVOKED);
        verify(systemLogService).log(studentUser, SharingPermissionServiceImpl.ACTION_REVOKE, "Emergency_Contacts", 5,
                LogResult.SUCCESS, "cancelledPendingAlerts=2");
    }

    @Test
    void sameState_doesNothing() {
        contact(5, student, contactUser, true);

        service.setAlertPermission(studentUser, 5, true);

        verify(consentHistoryRepository, never()).save(any());
        verifyNoInteractions(systemLogService);
    }

    @Test
    void grant_rejectsInvitationNotYetAccepted() {
        contact(5, student, null, false);

        assertError(() -> service.setAlertPermission(studentUser, 5, true), ErrorCode.CONTACT_NOT_VERIFIED);
        verify(consentHistoryRepository, never()).save(any());
    }

    @Test
    void rejectsContactOfAnotherStudentOrDeleted() {
        Student other = Student.builder().studentId(99).build();
        contact(5, other, contactUser, false);
        EmergencyContact deleted = contact(6, student, contactUser, false);
        deleted.setDeletedAt(LocalDateTime.now());

        assertError(() -> service.setAlertPermission(studentUser, 5, true), ErrorCode.CONTACT_NOT_FOUND);
        assertError(() -> service.setAlertPermission(studentUser, 6, true), ErrorCode.CONTACT_NOT_FOUND);
        assertError(() -> service.history(studentUser, 5), ErrorCode.CONTACT_NOT_FOUND);
        assertError(() -> service.setAlertPermission(studentUser, 404, true), ErrorCode.CONTACT_NOT_FOUND);
    }

    @Test
    void canReceiveAlerts_onlyWhenAcceptedVerifiedPermittedAndActive() {
        EmergencyContact ok = contact(1, student, contactUser, true);
        assertThat(service.canReceiveAlerts(ok)).isTrue();

        EmergencyContact noPermission = contact(2, student, contactUser, false);
        assertThat(service.canReceiveAlerts(noPermission)).isFalse();

        EmergencyContact pending = contact(3, student, null, true);
        assertThat(service.canReceiveAlerts(pending)).isFalse();

        User locked = User.builder().userId(21).role(UserRole.CONTACT).status(UserStatus.LOCKED).build();
        EmergencyContact lockedContact = contact(4, student, locked, true);
        assertThat(service.canReceiveAlerts(lockedContact)).isFalse();

        assertThat(service.canReceiveAlerts(null)).isFalse();
    }

    // ---------------------------------------------------------------- removeContact (SE1-20)

    @Test
    void remove_acceptedWithPermission_revokesCancelsAlertsAndSoftDeletes() {
        EmergencyContact contact = contact(5, student, contactUser, true);
        when(emergencyAlertRepository.cancelPendingForContact(eq(5), eq(DeliveryStatus.PENDING),
                eq(DeliveryStatus.CANCELLED), any())).thenReturn(1);

        service.removeContact(studentUser, 5);

        assertThat(contact.getAlertPermission()).isFalse();
        assertThat(contact.getDeletedAt()).isNotNull();
        ArgumentCaptor<ConsentHistory> history = ArgumentCaptor.forClass(ConsentHistory.class);
        verify(consentHistoryRepository).save(history.capture());
        assertThat(history.getValue().getAction()).isEqualTo(ConsentAction.REVOKED);
        verify(systemLogService).log(studentUser, SharingPermissionServiceImpl.ACTION_REMOVE, "Emergency_Contacts", 5,
                LogResult.SUCCESS, "cancelledPendingAlerts=1");
        verify(contactInvitationService, never()).revoke(any(), any());
    }

    @Test
    void remove_acceptedWithoutPermission_onlySoftDeletes() {
        EmergencyContact contact = contact(5, student, contactUser, false);

        service.removeContact(studentUser, 5);

        assertThat(contact.getDeletedAt()).isNotNull();
        verify(consentHistoryRepository, never()).save(any());
        verify(emergencyAlertRepository, never()).cancelPendingForContact(any(), any(), any(), any());
        verify(systemLogService).log(studentUser, SharingPermissionServiceImpl.ACTION_REMOVE, "Emergency_Contacts", 5,
                LogResult.SUCCESS, null);
    }

    @Test
    void remove_pendingInvitation_delegatesToRevoke() {
        EmergencyContact contact = contact(6, student, null, false);

        service.removeContact(studentUser, 6);

        verify(contactInvitationService).revoke(studentUser, 6);
        assertThat(contact.getDeletedAt()).isNull(); // revoke tự xóa mềm, service này không đụng vào
        verify(systemLogService, never()).log(any(), eq(SharingPermissionServiceImpl.ACTION_REMOVE), any(), any(), any(), any());
    }

    @Test
    void remove_rejectsContactOfAnotherStudentOrMissing() {
        Student other = Student.builder().studentId(99).build();
        contact(7, other, contactUser, true);
        when(contactRepository.findById(8)).thenReturn(Optional.empty());

        assertError(() -> service.removeContact(studentUser, 7), ErrorCode.CONTACT_NOT_FOUND);
        assertError(() -> service.removeContact(studentUser, 8), ErrorCode.CONTACT_NOT_FOUND);
        verify(contactInvitationService, never()).revoke(any(), any());
    }
}
