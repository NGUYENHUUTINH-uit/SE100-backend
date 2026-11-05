package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.profile.StudentProfileResponse;
import com.se100.se100backend.dto.profile.UpdateStudentProfileRequest;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.service.StudentProfileService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.util.PhoneNumberNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class StudentProfileServiceImpl implements StudentProfileService {

    private final StudentRepository studentRepository;
    private final SystemLogService systemLogService;

    private static final String TARGET = "Students";
    private static final String ACTION_VIEW = "STUDENT_PROFILE_VIEW";
    private static final String ACTION_UPDATE = "STUDENT_PROFILE_UPDATE";

    @Override
    @Transactional(readOnly = true)
    public StudentProfileResponse getProfile(User user) {
        Student student = studentRepository.findById(user.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_NOT_FOUND));

        systemLogService.log(user, ACTION_VIEW, TARGET, student.getStudentId(), LogResult.SUCCESS, null);

        return toResponse(student);
    }

    @Override
    @Transactional
    public StudentProfileResponse updateProfile(User user, UpdateStudentProfileRequest request) {
        Student student = studentRepository.findById(user.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_NOT_FOUND));

        if (request.getPhoneNumber() != null) {
            String rawPhone = request.getPhoneNumber().trim();
            if (rawPhone.isEmpty()) {
                student.setPhoneNumber(null);
                student.setIsPhoneVerified(false);
            } else {
                String normalizedPhone = PhoneNumberNormalizer.normalize(rawPhone)
                        .orElseThrow(() -> new AppException(ErrorCode.PHONE_INVALID));
                if (!Objects.equals(student.getPhoneNumber(), normalizedPhone)) {
                    student.setPhoneNumber(normalizedPhone);
                    student.setIsPhoneVerified(false);
                }
            }
        }

        if (request.getCurrentAddress() != null) {
            student.setCurrentAddress(request.getCurrentAddress().trim());
        }

        if (request.getDateOfBirth() != null) {
            student.setDateOfBirth(request.getDateOfBirth());
        }

        if (request.getGender() != null) {
            student.setGender(request.getGender().trim());
        }

        Student saved = studentRepository.save(student);

        systemLogService.log(user, ACTION_UPDATE, TARGET, saved.getStudentId(), LogResult.SUCCESS, null);

        return toResponse(saved);
    }

    private StudentProfileResponse toResponse(Student student) {
        return StudentProfileResponse.builder()
                .studentId(student.getStudentId())
                .studentCode(student.getStudentCode())
                .fullName(student.getFullName())
                .email(student.getEmail())
                .phoneNumber(student.getPhoneNumber())
                .isPhoneVerified(student.getIsPhoneVerified())
                .isEmailVerified(student.getIsEmailVerified())
                .dateOfBirth(student.getDateOfBirth())
                .gender(student.getGender())
                .university(student.getUniversity())
                .faculty(student.getFaculty())
                .major(student.getMajor())
                .admissionYear(student.getAdmissionYear())
                .currentAddress(student.getCurrentAddress())
                .build();
    }
}
