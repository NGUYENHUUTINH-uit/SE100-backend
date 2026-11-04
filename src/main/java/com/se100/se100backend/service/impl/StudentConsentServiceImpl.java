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
import com.se100.se100backend.service.StudentConsentService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class StudentConsentServiceImpl implements StudentConsentService {

    static final String ACTION_CONSENT_GRANT = "CONSENT_GRANT";

    private final StudentConsentRepository consentRepository;
    private final StudentRepository studentRepository;
    private final SystemLogService systemLogService;

    @Override
    @Transactional(readOnly = true)
    public List<ConsentStatusResponse> getStatus(User student) {
        return toStatus(latestByScope(history(student.getUserId())));
    }

    @Override
    @Transactional
    public List<ConsentStatusResponse> grant(User studentUser, Set<ConsentScope> scopes, String policyVersion) {
        Map<ConsentScope, StudentConsent> latest = latestByScope(history(studentUser.getUserId()));
        Student student = studentRepository.getReferenceById(studentUser.getUserId());
        // Chỉ ghi phạm vi chưa đang ở trạng thái đồng ý, để gọi lại nhiều lần không sinh dòng thừa
        List<ConsentScope> newlyGranted = scopes.stream()
                .filter(scope -> latest.get(scope) == null || latest.get(scope).getAction() != ConsentAction.GRANTED)
                .sorted()
                .toList();
        for (ConsentScope scope : newlyGranted) {
            latest.put(scope, consentRepository.save(StudentConsent.builder()
                    .student(student)
                    .scopeType(scope)
                    .action(ConsentAction.GRANTED)
                    .policyVersion(policyVersion)
                    .build()));
        }
        if (!newlyGranted.isEmpty()) {
            systemLogService.log(studentUser, ACTION_CONSENT_GRANT, "Students", studentUser.getUserId(),
                    LogResult.SUCCESS, newlyGranted.toString());
        }
        return toStatus(latest);
    }

    /** FR-03: phạm vi đang được đồng ý là phạm vi có bản ghi mới nhất là GRANTED */
    static EnumSet<ConsentScope> grantedScopes(List<StudentConsent> newestFirst) {
        EnumSet<ConsentScope> granted = EnumSet.noneOf(ConsentScope.class);
        latestByScope(newestFirst).forEach((scope, consent) -> {
            if (consent.getAction() == ConsentAction.GRANTED) {
                granted.add(scope);
            }
        });
        return granted;
    }

    private List<StudentConsent> history(Integer studentId) {
        return consentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(studentId);
    }

    private static Map<ConsentScope, StudentConsent> latestByScope(List<StudentConsent> newestFirst) {
        Map<ConsentScope, StudentConsent> latest = new EnumMap<>(ConsentScope.class);
        newestFirst.forEach(consent -> latest.putIfAbsent(consent.getScopeType(), consent));
        return latest;
    }

    private static List<ConsentStatusResponse> toStatus(Map<ConsentScope, StudentConsent> latest) {
        return Arrays.stream(ConsentScope.values()).map(scope -> {
            StudentConsent consent = latest.get(scope);
            return ConsentStatusResponse.builder()
                    .scope(scope)
                    .granted(consent != null && consent.getAction() == ConsentAction.GRANTED)
                    .decidedAt(consent != null ? consent.getConsentedAt() : null)
                    .build();
        }).toList();
    }
}
