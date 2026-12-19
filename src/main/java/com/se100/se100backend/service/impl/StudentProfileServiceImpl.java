package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.profile.StudentProfileResponse;
import com.se100.se100backend.dto.profile.UpdateStudentProfileRequest;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.StudentRosterRepository;
import com.se100.se100backend.service.StudentProfileService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import com.se100.se100backend.util.PhoneNumberNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class StudentProfileServiceImpl implements StudentProfileService {

    private final StudentRepository studentRepository;
    private final StudentRosterRepository rosterRepository;
    private final SystemLogService systemLogService;
    private UserAvatarService userAvatarService;

    @Autowired(required = false)
    public void setUserAvatarService(UserAvatarService userAvatarService) {
        this.userAvatarService = userAvatarService;
    }

    private static final String TARGET = "Students";
    private static final String ACTION_VIEW = "STUDENT_PROFILE_VIEW";
    private static final String ACTION_UPDATE = "STUDENT_PROFILE_UPDATE";

    @Override
    @Transactional
    public StudentProfileResponse getProfile(User user) {
        Student student = studentRepository.findById(user.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_NOT_FOUND));

        syncWithRosterIfIncomplete(student);

        systemLogService.log(user, ACTION_VIEW, TARGET, student.getStudentId(), LogResult.SUCCESS, null);

        return toResponse(student);
    }

    private void syncWithRosterIfIncomplete(Student student) {
        if (student.getDateOfBirth() != null && student.getGender() != null && student.getFaculty() != null
                && student.getPhoneNumber() != null && student.getCurrentAddress() != null) {
            return;
        }

        try {
            rosterRepository.findByStudentCodeAndSchoolEmailIgnoreCase(student.getStudentCode(), student.getEmail())
                    .ifPresent(roster -> {
                        boolean changed = false;
                        if (student.getDateOfBirth() == null && roster.getDateOfBirth() != null) {
                            student.setDateOfBirth(roster.getDateOfBirth());
                            changed = true;
                        }
                        if (student.getGender() == null && StringUtils.hasText(roster.getGender())) {
                            student.setGender(roster.getGender());
                            changed = true;
                        }
                        if (student.getPhoneNumber() == null && StringUtils.hasText(roster.getPhoneNumber())) {
                            PhoneNumberNormalizer.normalize(roster.getPhoneNumber())
                                    .ifPresent(student::setPhoneNumber);
                            changed = true;
                        }
                        if (student.getFaculty() == null && StringUtils.hasText(roster.getFaculty())) {
                            student.setFaculty(roster.getFaculty());
                            changed = true;
                        }
                        if (student.getMajor() == null && StringUtils.hasText(roster.getMajor())) {
                            student.setMajor(roster.getMajor());
                            changed = true;
                        }
                        if (student.getAdmissionYear() == null && roster.getAdmissionYear() != null) {
                            student.setAdmissionYear(roster.getAdmissionYear());
                            changed = true;
                        }
                        if (student.getUniversity() == null) {
                            student.setUniversity(StringUtils.hasText(roster.getUniversity())
                                    ? roster.getUniversity()
                                    : "Trường ĐH Công nghệ Thông tin");
                            changed = true;
                        }
                        if (student.getCurrentAddress() == null && StringUtils.hasText(roster.getHomeAddress())) {
                            student.setCurrentAddress(roster.getHomeAddress());
                            changed = true;
                        }
                        if (changed) {
                            studentRepository.save(student);
                        }
                    });
        } catch (Exception ex) {
            log.warn(">>> [ProfileSync] Không thể tự động đồng bộ từ Student_Roster (CSDL có thể đang chờ chạy migration V9): {}", ex.getMessage());
        }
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

        if (request.getPersonalEmail() != null) {
            String rawEmail = request.getPersonalEmail().trim();
            student.setPersonalEmail(rawEmail.isEmpty() ? null : rawEmail);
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
                .personalEmail(student.getPersonalEmail() != null ? student.getPersonalEmail() : student.getEmail())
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
                .avatarUrl(userAvatarService != null ? userAvatarService.resolveAvatarUrl(student.getStudentId()) : null)
                .build();
    }
}
