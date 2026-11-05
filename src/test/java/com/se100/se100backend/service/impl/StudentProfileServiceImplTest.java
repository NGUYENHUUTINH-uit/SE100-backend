package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.profile.StudentProfileResponse;
import com.se100.se100backend.dto.profile.UpdateStudentProfileRequest;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StudentProfileServiceImplTest {

    private StudentRepository studentRepository;
    private SystemLogService systemLogService;
    private StudentProfileServiceImpl profileService;

    private User studentUser;
    private Student studentEntity;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        systemLogService = mock(SystemLogService.class);
        profileService = new StudentProfileServiceImpl(studentRepository, systemLogService);

        studentUser = User.builder()
                .userId(1)
                .username("21520001")
                .role(UserRole.STUDENT)
                .build();

        studentEntity = Student.builder()
                .studentId(1)
                .studentCode("21520001")
                .fullName("Nguyễn Văn A")
                .email("21520001@gm.uit.edu.vn")
                .phoneNumber("+84912345678")
                .isPhoneVerified(true)
                .isEmailVerified(true)
                .dateOfBirth(LocalDate.of(2003, 5, 20))
                .gender("Nam")
                .university("Trường ĐH Công nghệ Thông tin - ĐHQG-HCM")
                .faculty("Khoa Mạng máy tính & Truyền thông")
                .major("An toàn thông tin")
                .admissionYear(2021)
                .currentAddress("KTX Khu B, ĐHQG-HCM")
                .user(studentUser)
                .build();
    }

    @Test
    void getProfile_success() {
        when(studentRepository.findById(1)).thenReturn(Optional.of(studentEntity));

        StudentProfileResponse response = profileService.getProfile(studentUser);

        assertThat(response).isNotNull();
        assertThat(response.getStudentCode()).isEqualTo("21520001");
        assertThat(response.getFullName()).isEqualTo("Nguyễn Văn A");
        assertThat(response.getPhoneNumber()).isEqualTo("+84912345678");
        assertThat(response.getCurrentAddress()).isEqualTo("KTX Khu B, ĐHQG-HCM");

        verify(systemLogService).log(eq(studentUser), eq("STUDENT_PROFILE_VIEW"), eq("Students"), eq(1), eq(LogResult.SUCCESS), isNull());
    }

    @Test
    void getProfile_studentNotFound_throwsException() {
        when(studentRepository.findById(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.getProfile(studentUser))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.STUDENT_NOT_FOUND);
    }

    @Test
    void updateProfile_success_updatesPhoneAndAddress_resetsPhoneVerified() {
        when(studentRepository.findById(1)).thenReturn(Optional.of(studentEntity));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateStudentProfileRequest req = UpdateStudentProfileRequest.builder()
                .phoneNumber("0987654321")
                .currentAddress("KTX Khu A, Phòng 302")
                .gender("Nam")
                .build();

        StudentProfileResponse response = profileService.updateProfile(studentUser, req);

        assertThat(response.getPhoneNumber()).isEqualTo("+84987654321");
        assertThat(response.getCurrentAddress()).isEqualTo("KTX Khu A, Phòng 302");
        assertThat(response.getIsPhoneVerified()).isFalse();

        verify(studentRepository).save(studentEntity);
        verify(systemLogService).log(eq(studentUser), eq("STUDENT_PROFILE_UPDATE"), eq("Students"), eq(1), eq(LogResult.SUCCESS), isNull());
    }

    @Test
    void updateProfile_invalidPhoneNumber_throwsException() {
        when(studentRepository.findById(1)).thenReturn(Optional.of(studentEntity));

        UpdateStudentProfileRequest req = UpdateStudentProfileRequest.builder()
                .phoneNumber("invalid-phone")
                .build();

        assertThatThrownBy(() -> profileService.updateProfile(studentUser, req))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.PHONE_INVALID);
    }
}
