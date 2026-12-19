package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.support.CreateSupportRequest;
import com.se100.se100backend.dto.support.SupportRequestResponse;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupportRequestServiceImplTest {

    @Mock
    private SupportRequestRepository supportRequestRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private SystemLogService systemLogService;

    @InjectMocks
    private SupportRequestServiceImpl supportRequestService;

    private User studentUserA;
    private Student studentA;

    private User studentUserB;
    private Student studentB;

    @BeforeEach
    void setUp() {
        studentUserA = User.builder().userId(101).username("21520001").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        studentA = Student.builder().studentId(101).studentCode("21520001").fullName("Sinh viên A").phoneNumber("0911111111").build();

        studentUserB = User.builder().userId(102).username("21520002").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        studentB = Student.builder().studentId(102).studentCode("21520002").fullName("Sinh viên B").phoneNumber("0922222222").build();
    }

    @Test
    void studentACannotSeeRequestsOfStudentB() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(studentA));
        when(studentRepository.findById(102)).thenReturn(Optional.of(studentB));

        SupportRequest reqA = SupportRequest.builder()
                .requestId(1)
                .requestCode("YC-20261102-AAAAAA")
                .student(studentA)
                .issueGroup(IssueGroup.ACADEMIC)
                .status(RequestStatus.PENDING)
                .description("Yêu cầu của sinh viên A")
                .build();

        SupportRequest reqB = SupportRequest.builder()
                .requestId(2)
                .requestCode("YC-20261102-BBBBBB")
                .student(studentB)
                .issueGroup(IssueGroup.FINANCIAL)
                .status(RequestStatus.PENDING)
                .description("Yêu cầu của sinh viên B")
                .build();

        when(supportRequestRepository.findAllByStudentAndDeletedAtIsNullOrderByCreatedAtDesc(studentA)).thenReturn(List.of(reqA));
        when(supportRequestRepository.findAllByStudentAndDeletedAtIsNullOrderByCreatedAtDesc(studentB)).thenReturn(List.of(reqB));

        List<SupportRequestResponse> listA = supportRequestService.listMyRequests(studentUserA);
        List<SupportRequestResponse> listB = supportRequestService.listMyRequests(studentUserB);

        assertEquals(1, listA.size());
        assertEquals("YC-20261102-AAAAAA", listA.get(0).getRequestCode());

        assertEquals(1, listB.size());
        assertEquals("YC-20261102-BBBBBB", listB.get(0).getRequestCode());

        // Sinh viên A tuyệt đối không nhìn thấy mã yêu cầu hay mô tả của sinh viên B
        assertTrue(listA.stream().noneMatch(r -> r.getRequestCode().equals(reqB.getRequestCode())));
        assertTrue(listB.stream().noneMatch(r -> r.getRequestCode().equals(reqA.getRequestCode())));
    }

    @Test
    void createRequest_success_usesFallbackPhoneWhenPhoneNotProvided() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(studentA));
        when(supportRequestRepository.save(any(SupportRequest.class))).thenAnswer(invocation -> {
            SupportRequest req = invocation.getArgument(0);
            req.setRequestId(1);
            return req;
        });

        CreateSupportRequest request = CreateSupportRequest.builder()
                .issueGroup(IssueGroup.ACADEMIC)
                .description("Em đang gặp khó khăn trong việc cân bằng học tập và thi cử.")
                .contactPhone(null) // Không điền số điện thoại
                .build();

        SupportRequestResponse response = supportRequestService.createRequest(studentUserA, request);

        assertNotNull(response);
        assertNotNull(response.getRequestCode());
        assertTrue(response.getRequestCode().startsWith("YC-"));
        assertEquals("0911111111", response.getContactPhone()); // Tự động fallback sang SĐT của Student A
        assertEquals(RequestStatus.PENDING, response.getStatus());
        verify(systemLogService).log(eq(studentUserA), eq(SupportRequestServiceImpl.LOG_ACTION_CREATE), eq("SupportRequest"),
                eq(1), eq(LogResult.SUCCESS), argThat(note -> note.contains(response.getRequestCode()) && !note.contains("cân bằng")));
    }

    @Test
    void createRequest_retriesWhenCodeCollides() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(studentA));
        // Lần đầu ném DataIntegrityViolationException (trùng code trong DB), lần hai lưu thành công
        when(supportRequestRepository.save(any(SupportRequest.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate key"))
                .thenAnswer(invocation -> {
                    SupportRequest req = invocation.getArgument(0);
                    req.setRequestId(1);
                    return req;
                });

        CreateSupportRequest request = CreateSupportRequest.builder()
                .issueGroup(IssueGroup.OTHER)
                .description("Mô tả khó khăn hợp lệ với độ dài hơn 10 ký tự.")
                .contactPhone("0987654321")
                .build();

        SupportRequestResponse response = supportRequestService.createRequest(studentUserA, request);

        assertNotNull(response);
        verify(supportRequestRepository, times(2)).save(any(SupportRequest.class));
    }

    @Test
    void createRequest_failsWhenDescriptionTooShortAfterTrim() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(studentA));

        CreateSupportRequest request = CreateSupportRequest.builder()
                .issueGroup(IssueGroup.ACADEMIC)
                .description("   ngắn   ") // Sau khi trim chỉ có 4 ký tự
                .build();

        assertThrows(AppException.class, () -> supportRequestService.createRequest(studentUserA, request));
        verifyNoInteractions(systemLogService);
    }

    @Test
    void listMyRequests_marksManualAlertNotRatableAndClosedNormalRatable() {
        Counselor cns = Counselor.builder().counselorId(200).fullName("ThS. Minh").build();
        SupportRequest normalClosed = SupportRequest.builder()
                .requestId(1).requestCode("YC-1").student(studentA).source(RequestSource.NORMAL)
                .status(RequestStatus.CLOSED).assignedTo(cns).build();
        SupportRequest sosClosed = SupportRequest.builder()
                .requestId(2).requestCode("SOS-2").student(studentA).source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.CLOSED).assignedTo(cns).isFalseSos(false).build();
        SupportRequest sosFalse = SupportRequest.builder()
                .requestId(3).requestCode("SOS-3").student(studentA).source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.CLOSED).assignedTo(cns).isFalseSos(true).build();
        SupportRequest manualClosed = SupportRequest.builder()
                .requestId(4).requestCode("CB-4").student(studentA).source(RequestSource.COUNSELOR_INITIATED)
                .status(RequestStatus.CLOSED).assignedTo(cns).build();

        when(studentRepository.findById(101)).thenReturn(Optional.of(studentA));
        when(supportRequestRepository.findAllByStudentAndDeletedAtIsNullOrderByCreatedAtDesc(studentA))
                .thenReturn(List.of(normalClosed, sosClosed, sosFalse, manualClosed));

        List<SupportRequestResponse> responses = supportRequestService.listMyRequests(studentUserA);
        assertEquals(4, responses.size());
        assertTrue(responses.get(0).getCanRate());
        assertTrue(responses.get(1).getCanRate());
        assertFalse(responses.get(2).getCanRate());
        assertFalse(responses.get(3).getCanRate());
    }
}

